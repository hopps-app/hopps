import { ApiService, createApiService, ApiServiceOptions } from './ApiService';

export { ORGANIZATION_PATH_PREFIX } from './AuthenticatedHttpClient';
export { ApiService, createApiService, ApiServiceOptions };

// Export all types from OrgService (includes generated statistics types)
export * from './services/OrgService';
export * from './types/User';

// Hoppler (AI assistant) client of the chatbot service. A namespace, because both generated clients export `Client`
// and `ApiException`: `new Hoppler.Client(baseUrl, httpClient)`.
export * as Hoppler from './services/HopplerService';
export { streamMessage, HopplerStreamError } from './hoppler/streamMessage';
export type { HopplerMode, HopplerDone, HopplerStreamEvent, StreamMessageOptions } from './hoppler/streamMessage';
export { AuthenticatedHttpClient, IConfig } from './AuthenticatedHttpClient';
