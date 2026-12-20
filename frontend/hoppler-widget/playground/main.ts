import { AuthenticatedHttpClient, Hoppler } from '@hopps/api-client';
import type { HopplerWidgetElement } from '../src';
import '../src';

const widget = document.querySelector<HopplerWidgetElement>('#widget')!;
const channel = document.querySelector<HTMLSelectElement>('#channel')!;
const lang = document.querySelector<HTMLSelectElement>('#lang')!;
const launcher = document.querySelector<HTMLInputElement>('#launcher')!;
const token = document.querySelector<HTMLTextAreaElement>('#token')!;
const result = document.querySelector<HTMLElement>('#result')!;

const currentToken = () => token.value.trim() || undefined;
widget.configure({ getToken: async () => currentToken() });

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
