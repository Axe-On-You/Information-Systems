import { useCallback, useEffect, useRef, useState } from 'react';
import {
    Alert, Button, Dialog, DialogActions, DialogContent, DialogTitle, Stack,
    Table, TableBody, TableCell, TableHead, TableRow, Typography
} from '@mui/material';
import api, { apiErrorMessage } from '../api/axios';

const statusLabels = {
    PROCESSING: 'Выполняется',
    SUCCESS: 'Успешно',
    FAILED: 'Ошибка'
};

export default function ImportDialog({ open, onClose, admin }) {
    const [file, setFile] = useState(null);
    const [busy, setBusy] = useState(false);
    const [message, setMessage] = useState(null);
    const [historyError, setHistoryError] = useState(null);
    const [history, setHistory] = useState({ data: [], hasNext: false });
    const [page, setPage] = useState(0);
    const requestId = useRef(0);

    const loadHistory = useCallback(async (requested = 0, signal) => {
        const id = ++requestId.current;
        try {
            const { data } = await api.get('/imports', { params: { page: requested }, signal });
            if (!signal?.aborted && requestId.current === id) {
                setHistoryError(null);
                setHistory(data);
                setPage(requested);
            }
        } catch (error) {
            if (!signal?.aborted && requestId.current === id) {
                setHistoryError(apiErrorMessage(error));
            }
        }
    }, []);

    useEffect(() => {
        const controller = new AbortController();
        if (open) void Promise.resolve().then(() => loadHistory(0, controller.signal));
        return () => controller.abort();
    }, [open, loadHistory]);

    async function upload(event) {
        event.preventDefault();
        if (!file || busy) return;
        const body = new FormData();
        body.append('file', file);
        setBusy(true);
        setMessage(null);
        try {
            const { data } = await api.post('/imports', body);
            setMessage({ severity: 'success', text: 'Импорт №' + data.id + '. Добавлено групп: ' + data.addedCount });
        } catch (error) {
            const id = error.response?.data?.id;
            setMessage({ severity: 'error', text: (id ? 'Импорт №' + id + '. ' : '') + apiErrorMessage(error) });
        } finally {
            await loadHistory();
            setBusy(false);
        }
    }

    return (
        <Dialog open={open} onClose={busy ? undefined : onClose} fullWidth maxWidth="md">
            <DialogTitle>Импорт учебных групп</DialogTitle>
            <DialogContent>
                <Stack component="form" onSubmit={upload} spacing={2} sx={{ mb: 3 }}>
                    <Typography color="text.secondary">TOML, до 1 МиБ и 200 групп в одном файле.</Typography>
                    <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} sx={{ alignItems: { sm: 'center' } }}>
                        <input aria-label="Файл TOML" type="file" accept=".toml,application/toml,text/plain"
                            onChange={event => setFile(event.target.files[0] ?? null)} disabled={busy} />
                        <Button type="submit" variant="contained" disabled={!file || busy}>
                            {busy ? 'Импортируем…' : 'Импортировать'}
                        </Button>
                        <Button href="/study-groups.toml" download>Скачать пример</Button>
                    </Stack>
                    {message && <Alert severity={message.severity}>{message.text}</Alert>}
                </Stack>
                <Typography variant="h6">{admin ? 'Все операции' : 'Мои операции'}</Typography>
                {historyError && <Alert severity="error">Не удалось загрузить историю. {historyError}</Alert>}
                <Table size="small">
                    <TableHead>
                        <TableRow>
                            {['ID', 'Дата', 'Пользователь', 'Статус', 'Добавлено', 'Подробности'].map(label =>
                                <TableCell key={label}>{label}</TableCell>)}
                        </TableRow>
                    </TableHead>
                    <TableBody>
                        {history.data.map(row => (
                            <TableRow key={row.id}>
                                <TableCell>{row.id}</TableCell>
                                <TableCell>{new Date(row.startedAt).toLocaleString('ru-RU')}</TableCell>
                                <TableCell>{row.username}</TableCell>
                                <TableCell>{statusLabels[row.status]}</TableCell>
                                <TableCell>{row.addedCount ?? '—'}</TableCell>
                                <TableCell sx={{ overflowWrap: 'anywhere' }}>{row.detail || '—'}</TableCell>
                            </TableRow>
                        ))}
                        {history.data.length === 0 && <TableRow>
                            <TableCell colSpan={6}>Операций пока нет</TableCell>
                        </TableRow>}
                    </TableBody>
                </Table>
                <Stack direction="row" spacing={1} sx={{ mt: 2, justifyContent: 'flex-end' }}>
                    <Button disabled={busy || page === 0} onClick={() => loadHistory(page - 1)}>Назад</Button>
                    <Button disabled={busy || !history.hasNext} onClick={() => loadHistory(page + 1)}>
                        Далее
                    </Button>
                    <Button disabled={busy} onClick={() => loadHistory(page)}>Обновить</Button>
                </Stack>
            </DialogContent>
            <DialogActions><Button disabled={busy} onClick={onClose}>Закрыть</Button></DialogActions>
        </Dialog>
    );
}
