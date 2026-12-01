import API from '../api/axios';

export const getProblemLanguageConfig = (problemId, language, config = {}) =>
    API.get(
        `/judge/test/${encodeURIComponent(problemId)}/config/${encodeURIComponent(language)}`,
        config
    ).then(({ data }) => data);

export const runCode = (submission, config = {}) =>
    API.post('/judge/run', submission, config).then(({ data }) => data);

export const submitCode = (submission, config = {}) =>
    API.post('/judge/submit', submission, config).then(({ data }) => data);

export const getJudgeErrorMessage = (error) => {
    const status = error.response?.status;
    if (status === 401) {
        return 'Please sign in again to run or submit code.';
    }
    if (status === 403) {
        return 'You do not have permission to run or submit code.';
    }

    const response = error.response?.data;
    const message = typeof response === 'string'
        ? response
        : response?.message || response?.detail || response?.error;

    if (message) return message;
    if (error.request) {
        return 'The judge service could not be reached. Check the API Gateway and try again.';
    }

    return error.message || 'Code execution failed. Please try again.';
};
