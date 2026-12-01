import API from '../api/axios';

export const joinMatchmakingQueue = (userId, level) =>
    API.post('/matchmaking/queue', { userId, level });

export const getMatchmakingStatus = (userId, config) =>
    API.get(`/matchmaking/queue/${encodeURIComponent(userId)}/status`, config);

export const leaveMatchmakingQueue = (userId) =>
    API.delete(`/matchmaking/queue/${encodeURIComponent(userId)}`);

export const subscribeToMatchmaking = async (userId, { signal, onMatch, onError }) => {
    try {
        const token = localStorage.getItem('token');
        const response = await fetch(
            `${API.defaults.baseURL}/matchmaking/queue/${encodeURIComponent(userId)}/events`,
            {
                headers: token ? { Authorization: ['Bearer', token].join(' ') } : {},
                signal,
            }
        );

        if (!response.ok) {
            throw new Error(`Matchmaking updates could not be connected (${response.status}).`);
        }
        if (!response.body) {
            throw new Error('The browser does not support live matchmaking updates.');
        }

        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let buffer = '';

        while (!signal.aborted) {
            const { value, done } = await reader.read();
            if (done) break;

            buffer += decoder.decode(value, { stream: true }).replaceAll('\r\n', '\n');
            const events = buffer.split('\n\n');
            buffer = events.pop() || '';

            events.forEach((event) => {
                const data = event
                    .split('\n')
                    .filter((line) => line.startsWith('data:'))
                    .map((line) => line.slice(5).trim())
                    .join('\n');
                if (!data) return;

                try {
                    const update = JSON.parse(data);
                    if (update.status === 'MATCHED') onMatch(update);
                } catch {
                    onError(new Error('A matchmaking update could not be read.'));
                }
            });
        }
    } catch (error) {
        if (!signal.aborted) onError(error);
    }
};

export const getMatchmakingErrorMessage = (error) => {
    const response = error.response?.data;
    const message = typeof response === 'string'
        ? response
        : response?.message || response?.detail || response?.error;

    if (message) return message;
    if (error.request) {
        return 'The matchmaking service could not be reached. Check the API Gateway and try again.';
    }

    return error.message || 'The matchmaking request failed. Please try again.';
};
