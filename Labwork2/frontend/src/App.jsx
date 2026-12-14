import { useCallback, useEffect, useRef, useState } from 'react';
import { Box, Button, CircularProgress, Container, CssBaseline, Snackbar, Alert } from '@mui/material';
import { useSelector, useDispatch } from 'react-redux';
import { fetchGroups, fetchPersons, hideNotification, resetGroups } from './store/groupSlice';
import Header from './components/Header';
import GroupTable from './components/GroupTable';
import GroupModal from './components/GroupModal';
import GroupViewModal from './components/GroupViewModal';
import PersonModal from './components/PersonModal';
import PersonListModal from './components/PersonListModal';
import SpecialOpsPanel from './components/SpecialOpsPanel';
import api, { API_BASE_URL, fetchSession } from './api/axios';
import Login from './components/Login';
import ImportDialog from './components/ImportDialog';

function StudyGroupApp({ session, onLogout }) {
    const dispatch = useDispatch();
    const { notification } = useSelector(state => state.groups);

    const [importOpen, setImportOpen] = useState(false);
    const [groupModalOpen, setGroupModalOpen] = useState(false);
    const [personModalOpen, setPersonModalOpen] = useState(false);
    const [personListModalOpen, setPersonListModalOpen] = useState(false);
    const [viewGroupId, setViewGroupId] = useState(null);
    const [dataRevision, setDataRevision] = useState(0);
    const [editingGroup, setEditingGroup] = useState(null);

    useEffect(() => {
        dispatch(fetchPersons());
        const eventSource = new EventSource(`${API_BASE_URL}/stream`);

        const handleUpdate = () => {
            setDataRevision(revision => revision + 1);
            dispatch(fetchGroups());
            dispatch(fetchPersons());
        };

        eventSource.addEventListener('open', handleUpdate);
        eventSource.addEventListener('update', handleUpdate);

        return () => {
            eventSource.removeEventListener('open', handleUpdate);
            eventSource.removeEventListener('update', handleUpdate);
            eventSource.close();
        };
    }, [dispatch]);

    const handleOpenGroup = (groupData = null) => {
        setEditingGroup(groupData);
        setGroupModalOpen(true);
    };

    const handleViewGroup = (id) => {
        setViewGroupId(id);
    };

    return (
        <>
            <CssBaseline />
            <Header
                username={session.username}
                onLogout={onLogout}
                onOpenImport={() => setImportOpen(true)}
                onOpenGroup={() => handleOpenGroup(null)}
                onOpenPerson={() => setPersonModalOpen(true)}
                onOpenPersonList={() => setPersonListModalOpen(true)}
            />

            <Container maxWidth="xl">
                <GroupTable
                    onEdit={handleOpenGroup}
                    onView={handleViewGroup}
                />
                <SpecialOpsPanel />
            </Container>

            {groupModalOpen && <GroupModal
                key={editingGroup?.id ?? 'create'}
                open={groupModalOpen}
                onClose={() => setGroupModalOpen(false)}
                editData={editingGroup}
            />}

            {viewGroupId !== null && <GroupViewModal
                key={viewGroupId}
                open={viewGroupId !== null}
                groupId={viewGroupId}
                dataRevision={dataRevision}
                onClose={() => setViewGroupId(null)}
            />}

            <PersonModal
                open={personModalOpen}
                onClose={() => setPersonModalOpen(false)}
            />

            <PersonListModal
                open={personListModalOpen}
                onClose={() => setPersonListModalOpen(false)}
            />

            {importOpen && <ImportDialog open={importOpen} admin={session.admin}
                onClose={() => {
                    setImportOpen(false);
                    dispatch(fetchGroups());
                    dispatch(fetchPersons());
                }}
            />}

            <Snackbar
                open={notification.open}
                autoHideDuration={6000}
                onClose={() => dispatch(hideNotification())}
                anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}
            >
                <Alert
                    onClose={() => dispatch(hideNotification())}
                    severity={notification.severity}
                    variant="filled"
                    sx={{ width: '100%' }}
                >
                    {notification.message}
                </Alert>
            </Snackbar>
        </>
    );
}

export default function App() {
    const [session, setSession] = useState(null);
    const dispatch = useDispatch();
    const account = useRef(null);
    const applySession = useCallback(next => {
        if (account.current !== next.username) {
            dispatch(resetGroups());
            account.current = next.username;
        }
        setSession(next);
    }, [dispatch]);
    const [failed, setFailed] = useState(false);

    const restore = useCallback(async () => {
        try {
            applySession(await fetchSession());
            setFailed(false);
        } catch {
            setFailed(true);
        }
    }, [applySession]);

    useEffect(() => {
        void Promise.resolve().then(restore);
        const expired = () => { void restore(); };
        window.addEventListener('session-expired', expired);
        return () => window.removeEventListener('session-expired', expired);
    }, [restore]);

    async function logout() {
        try {
            await api.post('/logout');
            await restore();
        } catch {
            window.location.reload();
        }
    }

    if (failed) return <Box sx={{ m: 4 }}>
        <Alert severity="error" action={<Button onClick={restore}>Повторить</Button>}>
            Не удалось подключиться к серверу
        </Alert>
    </Box>;
    if (!session) return <CircularProgress aria-label="Загрузка" sx={{ m: 4 }} />;
    if (!session.username) return <Login onLogin={applySession} />;
    return <StudyGroupApp session={session} onLogout={logout} />;
}
