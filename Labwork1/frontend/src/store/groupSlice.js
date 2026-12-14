import { createSlice, createAsyncThunk } from '@reduxjs/toolkit';
import api, { apiErrorMessage } from '../api/axios';

export const fetchGroups = createAsyncThunk(
    'groups/fetchGroups',
    async (_, { getState, rejectWithValue }) => {
        const { page, size, sortBy, asc, filters } = getState().groups;
        const params = new URLSearchParams({ page, size, sortBy, asc });

        Object.entries(filters).forEach(([key, value]) => {
            if (value !== '') params.append(key, value);
        });

        try {
            const response = await api.get('/study-groups', { params });
            return response.data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error));
        }
    }
);

export const fetchPersons = createAsyncThunk(
    'groups/fetchPersons',
    async (_, { rejectWithValue }) => {
        try {
            const response = await api.get('/persons');
            return response.data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error));
        }
    }
);

const initialState = {
    data: [],
    persons: [],
    total: 0,
    page: 1,
    size: 10,
    sortBy: 'id',
    asc: true,
    filters: {},
    groupsRequestId: null,
    personsRequestId: null,
    notification: { open: false, message: '', severity: 'info' }
};

const groupSlice = createSlice({
    name: 'groups',
    initialState,
    reducers: {
        setPagination: (state, action) => {
            state.page = action.payload.page;
            state.size = action.payload.size;
        },
        setSorting: (state, action) => {
            if (state.sortBy === action.payload) {
                state.asc = !state.asc;
            } else {
                state.sortBy = action.payload;
                state.asc = true;
            }
        },
        setFilter: (state, action) => {
            state.filters = { ...state.filters, ...action.payload };
            state.page = 1;
        },
        clearAllFilters: (state) => {
            state.filters = {};
            state.page = 1;
        },
        showNotification: (state, action) => {
            state.notification = {
                open: true,
                message: action.payload.message,
                severity: action.payload.severity || 'info'
            };
        },
        hideNotification: (state) => {
            state.notification.open = false;
        }
    },
    extraReducers: (builder) => {
        builder
            .addCase(fetchGroups.pending, (state, action) => {
                state.groupsRequestId = action.meta.requestId;
            })
            .addCase(fetchGroups.rejected, (state, action) => {
                if (state.groupsRequestId !== action.meta.requestId) return;
                state.notification = {
                    open: true,
                    severity: 'error',
                    message: 'Не удалось загрузить группы: ' + (action.payload || action.error.message)
                };
            })
            .addCase(fetchGroups.fulfilled, (state, action) => {
                if (state.groupsRequestId !== action.meta.requestId) return;
                state.data = action.payload.data;
                state.total = action.payload.total;
            })
            .addCase(fetchPersons.pending, (state, action) => {
                state.personsRequestId = action.meta.requestId;
            })
            .addCase(fetchPersons.rejected, (state, action) => {
                if (state.personsRequestId !== action.meta.requestId) return;
                state.notification = {
                    open: true,
                    severity: 'error',
                    message: 'Не удалось загрузить администраторов: ' + (action.payload || action.error.message)
                };
            })
            .addCase(fetchPersons.fulfilled, (state, action) => {
                if (state.personsRequestId !== action.meta.requestId) return;
                state.persons = action.payload;
            });
    }
});

export const { setPagination, setSorting, setFilter, clearAllFilters, showNotification, hideNotification } = groupSlice.actions;
export default groupSlice.reducer;