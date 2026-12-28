import { createStore } from 'zustand/vanilla';
import type { AnswerBlock, ChatBlock, ReportBlock } from '../chat/blocks';
import { safeStorage, type SafeStorage } from '../lib/safeStorage';
import type { ChatContext, Conversation } from '../transport/ChatTransport';
import type { HopplerChannel, HopplerLanguage, HopplerTheme, ReportMode } from './types';

export type { HopplerChannel, HopplerLanguage, HopplerTheme, ReportMode } from './types';

/** What only the host application knows. */
export interface WidgetConfig {
    /** Access token of the logged-in user, `undefined` when nobody is logged in. */
    getToken?: () => Promise<string | undefined>;
    /** The organization of the current browser tab, for hosts where a person belongs to several. */
    getOrganizationSlug?: () => string | undefined;
    /** The page the person is on, to pick the first starter question. Defaults to `location.pathname`. */
    getRoute?: () => string;
    /** Extra facts sent with a report, e.g. the current page. */
    clientMeta?: () => object;
}

/** A screenshot the person adds to a report: shown as a preview while it uploads and afterwards. */
export interface Screenshot {
    /** Known to the widget from the start, the server id only after the upload. */
    key: string;
    id?: string;
    previewUrl: string;
    status: 'uploading' | 'ready';
}

export interface WidgetState {
    channel: HopplerChannel;
    language: HopplerLanguage;
    theme: HopplerTheme;
    apiUrl: string;
    privacyUrl: string;
    /** Whether the widget shows its own launcher button. */
    launcher: boolean;
    config: WidgetConfig;

    open: boolean;
    /** The welcome leaves out the common questions: the host opened the panel from a help button. */
    hideStarters: boolean;
    /** Set while the panel is open in report mode. */
    mode: ReportMode | null;
    context: ChatContext | null;
    /** Whether the service answers: `null` until the first check, `false` when it cannot be reached. */
    available: boolean | null;
    conversation: Conversation | null;
    blocks: ChatBlock[];
    /** What the person has typed and not sent yet; kept while the panel is closed. */
    draft: string;
    /** The person chose "something else" for an open question, so the text field is shown. Not kept over a reload. */
    freeAnswer: boolean;
    /** The screenshots added so far. Not kept over a reload: the server still holds them and attaches them to the draft. */
    screenshots: Screenshot[];
    /** The drop zone replaces the text field while the person adds screenshots. */
    screenshotsOpen: boolean;

    setSettings(settings: Partial<Pick<WidgetState, 'channel' | 'language' | 'theme' | 'apiUrl' | 'privacyUrl' | 'launcher'>>): void;
    configure(config: WidgetConfig): void;
    openPanel(mode?: ReportMode, options?: { hideStarters?: boolean }): void;
    closePanel(): void;
    setContext(context: ChatContext | null): void;
    setAvailable(available: boolean): void;
    setConversation(conversation: Conversation | null): void;
    addBlocks(...blocks: ChatBlock[]): void;
    updateAnswer(id: string, change: Partial<AnswerBlock> | ((block: AnswerBlock) => Partial<AnswerBlock>)): void;
    updateReport(id: string, change: Partial<ReportBlock>): void;
    /** Marks every draft that is still open as closed, e.g. when a newer one arrives. */
    closeDrafts(): void;
    setMode(mode: ReportMode | null): void;
    setDraft(draft: string): void;
    setFreeAnswer(free: boolean): void;
    setScreenshotsOpen(open: boolean): void;
    addScreenshot(screenshot: Screenshot): void;
    updateScreenshot(key: string, change: Partial<Screenshot>): void;
    removeScreenshot(key: string): void;
    /** Forgets the conversation and everything shown, e.g. on logout or when the organization changes. */
    clearConversation(): void;
}

/**
 * Whether the widget may show itself. In the app it waits for the first check to succeed, so it never flashes up and
 * disappears again; the website checks nothing before the chat is opened and only stays away after a failed check.
 */
export function isAvailable(state: Pick<WidgetState, 'channel' | 'available'>): boolean {
    return state.channel === 'app' ? state.available === true : state.available !== false;
}

export const DEFAULT_PRIVACY_URL = 'https://hopps.app/datenschutz';
export const CHAT_KEY = 'hoppler:chat';

interface StoredChat {
    conversation: Conversation | null;
    blocks: ChatBlock[];
    mode: ReportMode | null;
}

/** One store per widget element, so two widgets on a page never share a chat. */
export function createWidgetStore(session: SafeStorage = safeStorage('session')) {
    const restored = readChat(session);

    const store = createStore<WidgetState>(set => ({
        channel: 'app',
        language: 'de',
        theme: 'light',
        apiUrl: '',
        privacyUrl: DEFAULT_PRIVACY_URL,
        launcher: true,
        config: {},

        open: false,
        hideStarters: false,
        mode: restored.mode,
        context: null,
        available: null,
        conversation: restored.conversation,
        blocks: restored.blocks,
        draft: '',
        freeAnswer: false,
        screenshots: [],
        screenshotsOpen: false,

        setSettings: settings => set(settings),
        configure: config => set({ config }),
        // A report in progress survives closing the panel; only sending, discarding or a new conversation ends it.
        openPanel: (mode, options) => set(state => ({ open: true, mode: mode ?? state.mode, hideStarters: options?.hideStarters ?? false })),
        closePanel: () => set({ open: false }),
        setContext: context => set({ context }),
        setAvailable: available => set({ available }),
        setConversation: conversation => set({ conversation }),
        addBlocks: (...blocks) => set(state => ({ blocks: [...state.blocks, ...blocks] })),
        updateAnswer: (id, change) =>
            set(state => ({
                blocks: state.blocks.map(block => {
                    if (block.kind !== 'answer' || block.id !== id) {
                        return block;
                    }
                    return { ...block, ...(typeof change === 'function' ? change(block) : change) };
                }),
            })),
        updateReport: (id, change) =>
            set(state => ({ blocks: state.blocks.map(block => (block.kind === 'report' && block.id === id ? { ...block, ...change } : block)) })),
        closeDrafts: () =>
            set(state => ({ blocks: state.blocks.map(block => (block.kind === 'report' && ['draft', 'failed'].includes(block.status) ? { ...block, status: 'closed' as const } : block)) })),
        setMode: mode => set({ mode }),
        setDraft: draft => set({ draft }),
        setFreeAnswer: freeAnswer => set({ freeAnswer }),
        setScreenshotsOpen: screenshotsOpen => set({ screenshotsOpen }),
        addScreenshot: screenshot => set(state => ({ screenshots: [...state.screenshots, screenshot] })),
        updateScreenshot: (key, change) => set(state => ({ screenshots: state.screenshots.map(shot => (shot.key === key ? { ...shot, ...change } : shot)) })),
        removeScreenshot: key => set(state => ({ screenshots: state.screenshots.filter(shot => shot.key !== key) })),
        clearConversation: () => set({ conversation: null, blocks: [], draft: '', context: null, mode: null, freeAnswer: false, screenshots: [], screenshotsOpen: false }),
    }));

    // A reload keeps the chat: the conversation and the texts live in sessionStorage, never in the URL or on a server.
    store.subscribe((state, previous) => {
        if (state.conversation === previous.conversation && state.blocks === previous.blocks && state.mode === previous.mode) {
            return;
        }
        if (!state.conversation && state.blocks.length === 0) {
            session.remove(CHAT_KEY);
        } else {
            session.set(CHAT_KEY, JSON.stringify(serialize(state)));
        }
    });

    return store;
}

export type WidgetStore = ReturnType<typeof createWidgetStore>;

/** An answer that was still streaming when the page went away can be retried after the reload. */
function serialize(state: Pick<WidgetState, 'conversation' | 'blocks' | 'mode'>): StoredChat {
    return {
        conversation: state.conversation,
        mode: state.mode,
        blocks: state.blocks.map(block => {
            if (block.kind === 'answer' && block.status === 'streaming') {
                return { ...block, status: 'failed' as const, failure: 'network' as const };
            }
            // A send that was interrupted by the reload is offered again.
            return block.kind === 'report' && block.status === 'sending' ? { ...block, status: 'failed' as const } : block;
        }),
    };
}

function readChat(session: SafeStorage): StoredChat {
    const empty: StoredChat = { conversation: null, blocks: [], mode: null };
    const raw = session.get(CHAT_KEY);
    if (!raw) {
        return empty;
    }
    try {
        const parsed = JSON.parse(raw);
        const conversation = typeof parsed?.conversation?.id === 'string' ? { id: parsed.conversation.id, token: typeof parsed.conversation.token === 'string' ? parsed.conversation.token : undefined } : null;
        const mode = ['FEATURE', 'BUG', 'COMPLAINT'].includes(parsed?.mode) ? (parsed.mode as ReportMode) : null;
        return { conversation, blocks: Array.isArray(parsed?.blocks) ? parsed.blocks : [], mode };
    } catch {
        return empty;
    }
}
