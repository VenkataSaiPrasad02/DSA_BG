import API from '../api/axios';

export const getCurrentBattle = (roomId, config = {}) =>
    API.get(`/battle/room/${encodeURIComponent(roomId)}/current`, config)
        .then(({ data }) => data);

export const getBattleProblems = (battleId, config = {}) =>
    API.get(`/battle/${encodeURIComponent(battleId)}/problems`, config)
        .then(({ data }) => data);

export const getBattleResults = (battleId, config = {}) =>
    API.get(`/battle/${encodeURIComponent(battleId)}/results`, config)
        .then(({ data }) => data);

export const getBattleWebSocketUrl = () => {
    if (import.meta.env.VITE_BATTLE_WS_URL) {
        return import.meta.env.VITE_BATTLE_WS_URL;
    }

    const apiUrl = new URL(
        import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080'
    );
    const protocol = apiUrl.protocol === 'https:' ? 'wss:' : 'ws:';
    return `${protocol}//${apiUrl.host}/battle-ws`;
};

export const getBattleErrorMessage = (error) => {
    const response = error.response?.data;
    const message = typeof response === 'string'
        ? response
        : response?.message || response?.detail || response?.error;

    if (message) return message;
    if (error.request) {
        return 'The battle service could not be reached. Check the API Gateway and try again.';
    }

    return error.message || 'The battle could not be loaded. Please try again.';
};
