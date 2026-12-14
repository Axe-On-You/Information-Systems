import { AppBar, Toolbar, Typography, Button, Box } from '@mui/material';

const Header = ({ onOpenGroup, onOpenPerson, onOpenPersonList, onOpenImport, username, onLogout }) => {
    return (
        <AppBar position="static" sx={{ mb: 4 }}>
            <Toolbar sx={{ gap: 2, py: 1, flexWrap: "wrap" }}>
                <Typography variant="h6" component="div" sx={{ flexGrow: 1 }}>
                    Управление учебными группами
                </Typography>
                <Box sx={{ gap: 1, display: 'flex', flexWrap: 'wrap' }}>
                    <Button color="inherit" variant="outlined" onClick={onOpenPersonList}>
                        Список ответственных
                    </Button>
                    <Button color="inherit" variant="outlined" onClick={onOpenPerson}>
                        Добавить ответственного
                    </Button>
                    <Button color="inherit" variant="outlined" onClick={onOpenGroup}>
                        Создать группу
                    </Button>
                    <Button color="inherit" variant="outlined" onClick={onOpenImport}>Импорт</Button>
                    <Button color="inherit" onClick={onLogout} aria-label="Выйти">
                        {username} · Выйти
                    </Button>
                </Box>
            </Toolbar>
        </AppBar>
    );
};

export default Header;