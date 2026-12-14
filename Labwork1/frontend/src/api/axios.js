import axios from 'axios';

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api';

const api = axios.create({
    baseURL: API_BASE_URL,
    headers: {
        'Content-Type': 'application/json'
    }
});

export function apiErrorMessage(error) {
    const data = error.response?.data;
    if (typeof data?.error === 'string') return data.error;
    if (data && typeof data === 'object') {
        const fields = Object.entries(data)
            .filter(([, message]) => typeof message === 'string')
            .map(([field, message]) => field + ': ' + message);
        if (fields.length) return fields.join(' | ');
    }
    return error.message || 'Ошибка сервера';
}

export default api;