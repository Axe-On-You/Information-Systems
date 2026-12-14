import { useState } from 'react';
import { Alert, Button, Container, CssBaseline, Paper, Stack, TextField, Typography } from '@mui/material';
import api, { fetchSession } from '../api/axios';

export default function Login({ onLogin }) {
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');

    async function submit(event) {
        event.preventDefault();
        const fields = new URLSearchParams(new FormData(event.currentTarget));
        setBusy(true);
        setError('');
        try {
            await api.post('/login', fields);
            onLogin(await fetchSession());
        } catch (failure) {
            setError(failure.response?.status === 401
                ? 'Неверное имя пользователя или пароль'
                : 'Не удалось войти. Обновите страницу и повторите попытку.');
        } finally {
            setBusy(false);
        }
    }

    return (
        <>
            <CssBaseline />
            <Container maxWidth="xs">
                <Paper sx={{ p: 4, mt: { xs: 6, sm: 12 } }} elevation={3}>
                    <Stack component="form" onSubmit={submit} spacing={2.5}>
                        <Typography component="h1" variant="h5">Учебные группы</Typography>
                        {error && <Alert severity="error">{error}</Alert>}
                        <TextField name="username" label="Пользователь" autoComplete="username" required autoFocus />
                        <TextField name="password" label="Пароль" type="password" autoComplete="current-password" required />
                        <Button type="submit" variant="contained" disabled={busy}>Войти</Button>
                    </Stack>
                </Paper>
            </Container>
        </>
    );
}
