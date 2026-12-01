import { useEffect, useState } from 'react';
import { Container, CssBaseline, Snackbar, Alert } from '@mui/material';
import { useSelector, useDispatch } from 'react-redux';
import { fetchGroups, fetchPersons, hideNotification } from './store/groupSlice';
import Header from './components/Header';
import GroupTable from './components/GroupTable';
import GroupModal from './components/GroupModal';
import GroupViewModal from './components/GroupViewModal';
import PersonModal from './components/PersonModal';
import PersonListModal from './components/PersonListModal';
import SpecialOpsPanel from './components/SpecialOpsPanel';
import { API_BASE_URL } from './api/axios';

function App() {
    const dispatch = useDispatch();
    const { notification } = useSelector(state => state.groups);

    const [groupModalOpen, setGroupModalOpen] = useState(false);
    const [personModalOpen, setPersonModalOpen] = useState(false);
    const [personListModalOpen, setPersonListModalOpen] = useState(false);
    const [viewGroupId, setViewGroupId] = useState(null);
    const [dataRevision, setDataRevision] = useState(0);
    const [editingGroup, setEditingGroup] = useState(null);

    useEffect(() => {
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

export default App;
