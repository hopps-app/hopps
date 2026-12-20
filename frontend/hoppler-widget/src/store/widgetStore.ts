import { createStore } from 'zustand/vanilla';
import { safeStorage, type SafeStorage } from '../lib/safeStorage';

export type HopplerChannel = 'app' | 'website';
export type HopplerLanguage = 'de' | 'en';
/** Report modes the host can open the panel in. */
export type ReportMode = 'FEATURE' | 'BUG' | 'COMPLAINT';

export interface WidgetConfig {
    /** Access token of the logged-in user, `undefined` when nobody is logged in. */
    getToken?: () => Promise<string | undefined>;
    /** Extra facts sent with a report, e.g. the current page. */
    clientMeta?: () => object;
}

export interface Conversation {
    id: string;
    /** Proof of ownership for anonymous callers. */
    token?: string;
}

export interface ChatMessage {
    id: string;
    role: 'user' | 'assistant';
    text: string;
}

export interface UploadState {
    id: string;
    name: string;
    status: 'uploading' | 'done' | 'error';
}

export interface WidgetState {
    channel: HopplerChannel;
    language: HopplerLanguage;
    apiUrl: string;
    /** Whether the widget shows its own launcher button. */
    launcher: boolean;
    config: WidgetConfig;

    open: boolean;
    /** Set while the panel is open in report mode. */
    mode: ReportMode | null;
    conversation: Conversation | null;
    messages: ChatMessage[];
    uploads: UploadState[];

    setSettings(settings: Partial<Pick<WidgetState, 'channel' | 'language' | 'apiUrl' | 'launcher'>>): void;
    configure(config: WidgetConfig): void;
    openPanel(mode?: ReportMode): void;
    closePanel(): void;
    setConversation(conversation: Conversation | null): void;
    addMessage(message: ChatMessage): void;
    setUpload(upload: UploadState): void;
}

export const CONVERSATION_KEY = 'hoppler:conversation';

/** One store per widget element, so two widgets on a page never share a chat. */
export function createWidgetStore(session: SafeStorage = safeStorage('session')) {
    const store = createStore<WidgetState>(set => ({
        channel: 'app',
        language: 'de',
        apiUrl: '',
        launcher: true,
        config: {},

        open: false,
        mode: null,
        conversation: readConversation(session),
        messages: [],
        uploads: [],

        setSettings: settings => set(settings),
        configure: config => set({ config }),
        openPanel: mode => set({ open: true, mode: mode ?? null }),
        closePanel: () => set({ open: false, mode: null }),
        setConversation: conversation => set({ conversation }),
        addMessage: message => set(state => ({ messages: [...state.messages, message] })),
        setUpload: upload =>
            set(state => ({
                uploads: state.uploads.some(u => u.id === upload.id) ? state.uploads.map(u => (u.id === upload.id ? upload : u)) : [...state.uploads, upload],
            })),
    }));

    // A reload keeps the chat: id and token live in sessionStorage, nothing else.
    store.subscribe((state, previous) => {
        if (state.conversation === previous.conversation) {
            return;
        }
        if (state.conversation) {
            session.set(CONVERSATION_KEY, JSON.stringify(state.conversation));
        } else {
            session.remove(CONVERSATION_KEY);
        }
    });

    return store;
}

export type WidgetStore = ReturnType<typeof createWidgetStore>;

function readConversation(session: SafeStorage): Conversation | null {
    const raw = session.get(CONVERSATION_KEY);
    if (!raw) {
        return null;
    }
    try {
        const parsed = JSON.parse(raw);
        return typeof parsed?.id === 'string' ? { id: parsed.id, token: typeof parsed.token === 'string' ? parsed.token : undefined } : null;
    } catch {
        return null;
    }
}
