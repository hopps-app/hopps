import { AuthenticatedHttpClient, Hoppler, HopplerStreamError, streamMessage } from '@hopps/api-client';
import type { WidgetState } from '../store/widgetStore';
import { TransportError, type AnswerKind, type ChatContext, type ChatTransport, type Conversation, type ReportDraft, type SendInput, type StreamEvent } from './ChatTransport';
import type { ReportMode } from '../store/types';

type Settings = () => Pick<WidgetState, 'apiUrl' | 'config'>;

/** The transport of the apps: talks to the chatbot service only through `@hopps/api-client`. */
export function createApiClientTransport(settings: Settings): ChatTransport {
    let token: string | undefined;

    // The token provider of the host is async, the HTTP client of the API client reads it synchronously.
    const prepare = async () => {
        token = await settings().config.getToken?.();
        const { apiUrl } = settings();
        const http = new AuthenticatedHttpClient({ getAccessToken: () => token });
        return { baseUrl: absolute(apiUrl), http, client: new Hoppler.Client(absolute(apiUrl), http) };
    };

    return {
        async getContext(): Promise<ChatContext> {
            const { client } = await prepare();
            return guard(async () => {
                const context = await client.getChatContext();
                return {
                    anonymous: context.anonymous,
                    displayName: context.displayName ?? undefined,
                    organizationName: context.organizationName ?? undefined,
                    reportKinds: context.reportKinds.filter((kind): kind is ReportMode => kind !== 'QUESTION'),
                    answersAvailable: context.answersAvailable,
                };
            });
        },

        async startConversation({ channel, lang }): Promise<Conversation> {
            const { client } = await prepare();
            return guard(async () => {
                const request = new Hoppler.StartConversationRequest({ channel: channel === 'app' ? 'APP' : 'WEBSITE', lang });
                const conversation = await client.startConversation(request);
                return { id: conversation.id, token: conversation.conversationToken ?? undefined };
            });
        },

        async *sendMessage(conversation: Conversation, input: SendInput, signal: AbortSignal): AsyncGenerator<StreamEvent> {
            const { http } = await prepare();
            try {
                for await (const event of streamMessage({
                    baseUrl: absolute(settings().apiUrl),
                    conversationId: conversation.id,
                    conversationToken: conversation.token,
                    text: input.text,
                    mode: input.mode,
                    http,
                    signal,
                })) {
                    yield event.type === 'text'
                        ? { type: 'chunk', text: event.text }
                        : {
                              type: 'done',
                              kind: event.done.kind as AnswerKind,
                              faqId: event.done.faqId,
                              choices: Array.isArray(event.done.choices) ? (event.done.choices as string[]) : undefined,
                              report: (event.done.report as ReportDraft | null | undefined) ?? undefined,
                              suggest: (event.done.suggest as ReportMode | null | undefined) ?? undefined,
                          };
                }
            } catch (error) {
                throw toTransportError(error);
            }
        },

        async submitReport(conversation, draft, clientMeta) {
            const { client } = await prepare();
            return guard(async () => {
                const request = new Hoppler.SubmitReportRequest({
                    conversationId: conversation.id,
                    type: draft.type,
                    topic: draft.topic as Hoppler.Topic,
                    title: draft.title,
                    description: draft.description,
                    attachmentIds: draft.attachmentIds,
                    clientMeta,
                });
                const submitted = await client.submitReport(conversation.token, request);
                return { id: submitted.id };
            });
        },

        async forwardQuestion(conversation) {
            const { client } = await prepare();
            return guard(async () => {
                const forwarded = await client.forwardQuestion(conversation.id, conversation.token);
                return { id: forwarded.id };
            });
        },

        async uploadAttachment(conversation, file) {
            const { client } = await prepare();
            return guard(async () => {
                const created = await client.uploadAttachment(conversation.token, conversation.id, { data: file, fileName: file.name });
                return { id: created.id };
            });
        },

        async deleteAttachment(conversation, id) {
            const { client } = await prepare();
            return guard(() => client.deleteAttachment(id, conversation.id, conversation.token));
        },
    };
}

/** Relative URLs (`/chatbot` behind a proxy) become absolute, the generated client needs a full base URL. */
function absolute(apiUrl: string): string {
    return apiUrl.startsWith('/') ? `${location.origin}${apiUrl}` : apiUrl;
}

async function guard<T>(call: () => Promise<T>): Promise<T> {
    try {
        return await call();
    } catch (error) {
        throw toTransportError(error);
    }
}

function toTransportError(error: unknown): Error {
    if (error instanceof DOMException && error.name === 'AbortError') {
        return error;
    }
    if (error instanceof HopplerStreamError) {
        return new TransportError(error.status, error.code);
    }
    if (error instanceof Hoppler.ApiException) {
        return new TransportError(error.status, codeOf(error.response));
    }
    return new TransportError(0);
}

/** An error body of the service names the case in `code`, e.g. ALREADY_FORWARDED; anything else has none. */
function codeOf(body: string | undefined): string | undefined {
    try {
        const code: unknown = JSON.parse(body ?? '').code;
        return typeof code === 'string' ? code : undefined;
    } catch {
        return undefined;
    }
}
