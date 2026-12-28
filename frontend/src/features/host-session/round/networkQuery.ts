/** How a round's network is loaded: once, because a saved problem never changes. */
export const networkQuery = { staleTime: Infinity, retry: false, refetchOnWindowFocus: false } as const
