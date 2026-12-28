import { AuthenticatedHttpClient, Hoppler } from '@hopps/api-client';
import type { HopplerWidgetElement } from '../src';
import '../src';
import { createApiClientTransport } from '../src/transport/ApiClientTransport';
import { createMockTransport, type MockScenario } from '../src/transport/MockTransport';

const widget = document.querySelector<HopplerWidgetElement>('#widget')!;
const channel = document.querySelector<HTMLSelectElement>('#channel')!;
const lang = document.querySelector<HTMLSelectElement>('#lang')!;
const launcher = document.querySelector<HTMLInputElement>('#launcher')!;
const token = document.querySelector<HTMLTextAreaElement>('#token')!;
const theme = document.querySelector<HTMLSelectElement>('#theme')!;
const backend = document.querySelector<HTMLSelectElement>('#backend')!;
const scenario = document.querySelector<HTMLSelectElement>('#scenario')!;
const result = document.querySelector<HTMLElement>('#result')!;

const currentToken = () => token.value.trim() || undefined;
widget.configure({ getToken: async () => currentToken() });

// The mock reads the scenario at every message, so switching it takes effect for the next question.
const mock = createMockTransport({ scenario: () => scenario.value as MockScenario });
const service = createApiClientTransport(() => ({ apiUrl: widget.getAttribute('api-url') ?? '', config: { getToken: async () => currentToken() } }) as never);
const applyBackend = () => widget.useTransport(backend.value === 'mock' ? mock : service);
backend.addEventListener('change', applyBackend);
applyBackend();

theme.addEventListener('change', () => widget.setAttribute('theme', theme.value));
document.querySelector('#reset')!.addEventListener('click', () => widget.reset());

channel.addEventListener('change', () => widget.setAttribute('channel', channel.value));
lang.addEventListener('change', () => widget.setAttribute('lang', lang.value));
launcher.addEventListener('change', () => widget.setAttribute('launcher', String(launcher.checked)));
document.querySelector('#open')!.addEventListener('click', () => widget.open());
document.querySelector('#open-bug')!.addEventListener('click', () => widget.open({ type: 'BUG' }));
document.querySelector('#close')!.addEventListener('click', () => widget.close());

document.querySelector('#check')!.addEventListener('click', async () => {
    result.textContent = 'Asking the service ...';
    const baseUrl = `${location.origin}${widget.getAttribute('api-url')}`;
    const client = new Hoppler.Client(baseUrl, new AuthenticatedHttpClient({ getAccessToken: currentToken }));
    try {
        const context = await client.getChatContext();
        const conversation = await client.startConversation(
            new Hoppler.StartConversationRequest({ channel: channel.value.toUpperCase() as Hoppler.ConversationChannel, lang: lang.value })
        );
        result.textContent = JSON.stringify({ context, conversation }, null, 2);
    } catch (error) {
        result.textContent = `Failed: ${error instanceof Error ? error.message : String(error)}`;
    }
});

// The host of the app opens its own report form when the chat cannot answer; here a message stands in for it.
widget.addEventListener('hoppler-fallback', () => window.alert('hoppler-fallback: the host opens its report form here.'));
