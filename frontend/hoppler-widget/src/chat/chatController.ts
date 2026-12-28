import type { WidgetStore } from '../store/widgetStore';
import { TransportError, type ChatTransport, type Conversation } from '../transport/ChatTransport';
import type { ReportMode } from '../store/types';
import type { AnswerBlock, FailureReason, ReportBlock } from './blocks';

export const MAX_MESSAGE_CHARS = 2000;
export const MAX_SCREENSHOTS = 3;
export const MAX_SCREENSHOT_BYTES = 5 * 1024 * 1024;
export const SCREENSHOT_TYPES = ['image/png', 'image/jpeg', 'image/webp'];

/** Why a screenshot was not added. */
export type ScreenshotError = 'type' | 'size' | 'limit' | 'failed';

export interface ChatController {
    /** Sends a question. Ignored while an answer is streaming or when the text is empty. */
    send(text: string): void;
    /** Asks again after a failed answer, in the same bubble. */
    retry(answerId: string): void;
    /** Starts a report: the following messages go to the report assistant, which asks the follow-up questions. */
    startReport(mode: ReportMode, opening: string): void;
    /** Sends the draft of a report to the team. */
    submitReport(reportId: string): Promise<void>;
    /** Passes the question of an unknown answer on to the team. */
    forwardQuestion(answerId: string): Promise<void>;
    /** Leaves report mode and closes the open drafts. */
    cancelReport(): void;
    /** The person wants to attach a screenshot: the drop zone replaces the text field. `label` is shown as their answer. */
    openScreenshots(label: string): void;
    /** The person does not want to report what Hoppler suggested: the question stays a normal one. */
    declineReport(label: string): void;
    /** Leaves the drop zone for the text field without answering the offer. */
    closeScreenshots(): void;
    /** Checks and uploads a screenshot. Resolves with the reason when it was not added. */
    addScreenshot(file: File): Promise<ScreenshotError | null>;
    /** Removes a screenshot again. */
    removeScreenshot(key: string): Promise<void>;
    /** Ends the screenshot step: sends `text` as the answer, so the draft follows with the screenshots. */
    finishScreenshots(text: string): void;
    /** Loads what is known about the person, for the greeting. */
    loadContext(): Promise<void>;
    /** Asks whether the service and its model answer and remembers it, so the launcher can stay away while it does not. */
    probe(): Promise<boolean>;
    /** Stops a running answer. */
    abort(): void;
    /** Ends the conversation and forgets what was shown. */
    reset(): void;
}

interface Dependencies {
    store: WidgetStore;
    transport: ChatTransport;
    newId?: () => string;
}

/** The chat logic without any UI: sends messages, streams answers into the store and maps errors to what is shown. */
export function createChatController({ store, transport, newId = () => crypto.randomUUID() }: Dependencies): ChatController {
    let running: AbortController | null = null;

    /** Drops the previews and the drop zone. The screenshots stay on the server for the draft. */
    function forgetScreenshots() {
        store.getState().screenshots.forEach(shot => URL.revokeObjectURL(shot.previewUrl));
        store.setState({ screenshots: [], screenshotsOpen: false });
    }

    const isBusy = () => store.getState().blocks.some(block => block.kind === 'answer' && block.status === 'streaming');

    async function ensureConversation(fresh = false): Promise<Conversation> {
        const existing = store.getState().conversation;
        if (existing && !fresh) {
            return existing;
        }
        const { channel, language, config } = store.getState();
        const conversation = await transport.startConversation({ channel, lang: language, organizationSlug: config.getOrganizationSlug?.() });
        store.getState().setConversation(conversation);
        return conversation;
    }

    async function run(answerId: string) {
        const block = store.getState().blocks.find((b): b is AnswerBlock => b.kind === 'answer' && b.id === answerId);
        if (!block) {
            return;
        }
        const controller = new AbortController();
        running = controller;
        store.getState().updateAnswer(answerId, { text: '', status: 'streaming', failure: undefined, answer: undefined });

        try {
            let finished = false;
            // A stored conversation can be gone (e.g. the service forgot it): start a new one once.
            for (let attempt = 0; attempt < 2 && !finished; attempt++) {
                try {
                    const conversation = await ensureConversation(attempt > 0);
                    for await (const event of transport.sendMessage(conversation, block.request, controller.signal)) {
                        if (event.type === 'chunk') {
                            store.getState().updateAnswer(answerId, current => ({ text: current.text + event.text }));
                        } else {
                            store.getState().updateAnswer(answerId, { status: 'done', answer: { kind: event.kind, faqId: event.faqId, choices: event.choices, suggest: event.suggest } });
                            if (event.report) {
                                // A new draft replaces the one before it.
                                store.getState().closeDrafts();
                                store.getState().addBlocks({ kind: 'report', id: newId(), draft: event.report, status: 'draft' });
                            }
                            finished = true;
                        }
                    }
                    if (!finished) {
                        throw new TransportError(0);
                    }
                } catch (error) {
                    if (attempt === 0 && error instanceof TransportError && error.status === 404 && store.getState().conversation) {
                        store.getState().setConversation(null);
                        continue;
                    }
                    throw error;
                }
            }
        } catch (error) {
            if (controller.signal.aborted) {
                return;
            }
            store.getState().updateAnswer(answerId, { status: 'failed', failure: failureOf(error) });
        } finally {
            if (running === controller) {
                running = null;
            }
        }
    }

    /** The page and what the host adds, as text only: the team sees it next to the report. */
    function clientMeta(): Record<string, string> {
        const { config } = store.getState();
        const meta: Record<string, unknown> = { route: config.getRoute?.() ?? location.pathname, ...config.clientMeta?.() };
        return Object.fromEntries(Object.entries(meta).map(([key, value]) => [key, String(value)]));
    }

    function ask(displayText: string, request: AnswerBlock['request']) {
        const answerId = newId();
        store.getState().setFreeAnswer(false);
        store.getState().addBlocks({ kind: 'user', id: newId(), text: displayText }, { kind: 'answer', id: answerId, text: '', status: 'streaming', request });
        void run(answerId);
    }

    const controller: ChatController = {
        send(text) {
            const trimmed = text.trim();
            if (!trimmed || trimmed.length > MAX_MESSAGE_CHARS || isBusy()) {
                return;
            }
            store.getState().setDraft('');
            ask(trimmed, { text: trimmed, mode: store.getState().mode ?? 'ASK' });
        },

        startReport(mode, opening) {
            if (isBusy()) {
                return;
            }
            store.getState().setMode(mode);
            store.getState().addBlocks({ kind: 'reportStart', id: newId(), mode });
            ask(opening, { text: opening, mode });
        },

        async submitReport(reportId) {
            const block = store.getState().blocks.find((b): b is ReportBlock => b.kind === 'report' && b.id === reportId);
            const conversation = store.getState().conversation;
            if (!block || !conversation || !['draft', 'failed'].includes(block.status)) {
                return;
            }
            store.getState().updateReport(reportId, { status: 'sending' });
            try {
                await transport.submitReport(conversation, block.draft, clientMeta());
                // The draft stays as it was; Hoppler confirms in a message of its own.
                store.getState().updateReport(reportId, { status: 'sent' });
                store.getState().addBlocks({ kind: 'notice', id: newId(), notice: 'reportSent' });
                store.getState().setMode(null);
            } catch {
                store.getState().updateReport(reportId, { status: 'failed' });
            }
        },

        async forwardQuestion(answerId) {
            const answer = store.getState().blocks.find((b): b is AnswerBlock => b.kind === 'answer' && b.id === answerId);
            const conversation = store.getState().conversation;
            if (!answer || !conversation || answer.answer?.kind !== 'UNKNOWN' || answer.forward === 'sending' || answer.forward === 'sent') {
                return;
            }
            store.getState().updateAnswer(answerId, { forward: 'sending' });
            try {
                await transport.forwardQuestion(conversation);
            } catch (error) {
                // The team has the question already: the same as having sent it
                if (!(error instanceof TransportError && error.code === 'ALREADY_FORWARDED')) {
                    store.getState().updateAnswer(answerId, { forward: 'failed' });
                    return;
                }
            }
            store.getState().updateAnswer(answerId, { forward: 'sent' });
            // A visitor of the website gets no answer from the team, which the notice says
            const visitor = store.getState().context?.anonymous === true;
            store.getState().addBlocks({ kind: 'notice', id: newId(), notice: visitor ? 'questionForwardedVisitor' : 'questionForwarded' });
        },

        cancelReport() {
            forgetScreenshots();
            store.getState().closeDrafts();
            store.getState().setMode(null);
        },

        openScreenshots(label) {
            if (isBusy()) {
                return;
            }
            store.getState().addBlocks({ kind: 'user', id: newId(), text: label });
            store.getState().setScreenshotsOpen(true);
        },

        declineReport(label) {
            if (isBusy()) {
                return;
            }
            store.getState().addBlocks({ kind: 'user', id: newId(), text: label });
        },

        closeScreenshots() {
            store.getState().setScreenshotsOpen(false);
        },

        async addScreenshot(file) {
            if (!SCREENSHOT_TYPES.includes(file.type)) {
                return 'type';
            }
            if (file.size > MAX_SCREENSHOT_BYTES) {
                return 'size';
            }
            if (store.getState().screenshots.length >= MAX_SCREENSHOTS) {
                return 'limit';
            }
            const key = newId();
            const previewUrl = URL.createObjectURL(file);
            store.getState().addScreenshot({ key, previewUrl, status: 'uploading' });
            try {
                const conversation = await ensureConversation();
                const created = await transport.uploadAttachment(conversation, file);
                store.getState().updateScreenshot(key, { id: created.id, status: 'ready' });
                return null;
            } catch (error) {
                store.getState().removeScreenshot(key);
                URL.revokeObjectURL(previewUrl);
                return error instanceof TransportError && error.status === 429 ? 'limit' : 'failed';
            }
        },

        async removeScreenshot(key) {
            const shot = store.getState().screenshots.find(s => s.key === key);
            const conversation = store.getState().conversation;
            if (!shot) {
                return;
            }
            store.getState().removeScreenshot(key);
            URL.revokeObjectURL(shot.previewUrl);
            if (shot.id && conversation) {
                try {
                    await transport.deleteAttachment(conversation, shot.id);
                } catch {
                    // The service removes screenshots that no report took after a day.
                }
            }
        },

        finishScreenshots(text) {
            if (isBusy()) {
                return;
            }
            forgetScreenshots();
            ask(text, { text, mode: store.getState().mode ?? 'ASK' });
        },

        retry(answerId) {
            const answer = store.getState().blocks.find((b): b is AnswerBlock => b.kind === 'answer' && b.id === answerId);
            if (answer?.status === 'failed' && !isBusy()) {
                void run(answerId);
            }
        },

        async loadContext() {
            if (store.getState().context) {
                return;
            }
            try {
                store.getState().setContext(await transport.getContext());
            } catch {
                // The greeting works without a name.
                store.getState().setContext({ anonymous: true });
            }
        },

        async probe() {
            let available = true;
            try {
                // The service is there; it is only of use when the model behind it answers too.
                available = (await transport.getContext()).answersAvailable !== false;
            } catch (error) {
                // Only a service that is gone or broken counts; a missing login or a limit still means it is there.
                available = !(error instanceof TransportError && (error.status === 0 || error.status >= 500));
            }
            store.getState().setAvailable(available);
            return available;
        },

        abort() {
            running?.abort();
            running = null;
        },

        reset() {
            running?.abort();
            running = null;
            forgetScreenshots();
            store.getState().clearConversation();
            // The greeting waits for the context, which the reset just forgot.
            void controller.loadContext();
        },
    };
    return controller;
}

function failureOf(error: unknown): FailureReason {
    if (error instanceof TransportError) {
        switch (error.status) {
            case 401:
                return 'sessionExpired';
            case 429:
                return 'rateLimited';
            case 503:
                return 'answersOff';
        }
    }
    return 'network';
}
