import { useEffect, useState } from 'react';
import {
    Dialog,
    DialogTitle,
    DialogContent,
    DialogActions,
    Button,
    TextField,
    Select,
    MenuItem,
    FormControl,
    InputLabel
} from '@mui/material';
import { useDispatch, useSelector } from 'react-redux';
import { fetchGroups, fetchPersons, showNotification } from '../store/groupSlice';
import api, { apiErrorMessage } from '../api/axios';

const emptyForm = {
    name: '',
    admissionYear: String(new Date().getFullYear()),
    campusCode: '',
    coordinates: { x: '', y: '' },
    studentsCount: '',
    expelledStudents: '',
    transferredStudents: '',
    formOfEducation: '',
    shouldBeExpelled: '',
    averageMark: '',
    semesterEnum: '',
    adminId: ''
};

const LONG_MIN = -9223372036854775808n;
const LONG_MAX = 9223372036854775807n;
const INT_MAX = 2147483647;
const isInteger = value => {
    if (!/^-?\d+$/.test(String(value))) return false;
    const integer = BigInt(value);
    return integer >= LONG_MIN && integer <= LONG_MAX;
};
const isPositiveLong = value => isInteger(value) && BigInt(value) > 0n;
const isPositiveInt = value => /^\d+$/.test(String(value)) && Number(value) > 0 && Number(value) <= INT_MAX;

const countFields = [
    { field: 'expelledStudents', label: 'Количество отчисленных студентов', required: true, validate: isPositiveLong },
    { field: 'shouldBeExpelled', label: 'Количество студентов к отчислению', required: true, validate: isPositiveInt },
    { field: 'averageMark', label: 'Средняя оценка', required: true, validate: isPositiveLong },
    { field: 'studentsCount', label: 'Количество студентов', required: false, validate: isPositiveLong },
    { field: 'transferredStudents', label: 'Количество переведённых студентов', required: false, validate: isPositiveInt }
];

const GroupModal = ({ open, onClose, editData }) => {
    const dispatch = useDispatch();
    const persons = useSelector(state => state.groups.persons);
    const [formData, setFormData] = useState(() => editData
        ? {
                name: editData.name,
                admissionYear: editData.admissionYear ?? '',
                campusCode: editData.campusCode ?? '',
                coordinates: {
                    x: editData.coordinates.x,
                    y: editData.coordinates.y
                },
                studentsCount: editData.studentsCount ?? '',
                expelledStudents: editData.expelledStudents,
                transferredStudents: editData.transferredStudents ?? '',
                formOfEducation: editData.formOfEducation || '',
                shouldBeExpelled: editData.shouldBeExpelled,
                averageMark: editData.averageMark,
                semesterEnum: editData.semesterEnum || '',
                adminId: editData.groupAdmin ? editData.groupAdmin.id : ''
        }
        : emptyForm);

    useEffect(() => {
        if (open) {
            dispatch(fetchPersons());
        }
    }, [open, dispatch]);

    const handleSubmit = async event => {
        event.preventDefault();

        for (const { field, label, required, validate } of countFields) {
            if (!required && formData[field] === '') continue;
            if (!validate(formData[field])) {
                dispatch(showNotification({
                    message: label + ' должно быть положительным целым числом в допустимом диапазоне',
                    severity: 'error'
                }));
                return;
            }
        }

        if (!formData.name.trim()) {
            dispatch(showNotification({
                message: 'Название группы не может быть пустым',
                severity: 'error'
            }));
            return;
        }

        if (
            !isInteger(formData.coordinates.x) ||
            !isInteger(formData.coordinates.y)
        ) {
            dispatch(showNotification({
                message: 'Координаты X и Y должны быть целыми числами',
                severity: 'error'
            }));
            return;
        }

        const payload = {
            name: formData.name,
            admissionYear: Number(formData.admissionYear),
            campusCode: formData.formOfEducation === 'DISTANCE_EDUCATION' ? null : formData.campusCode,
            ...(editData ? { version: editData.version } : {}),
            coordinates: {
                x: String(formData.coordinates.x),
                y: String(formData.coordinates.y)
            },
            studentsCount: formData.studentsCount !== ''
                ? String(formData.studentsCount)
                : null,
            expelledStudents: String(formData.expelledStudents),
            transferredStudents: formData.transferredStudents !== ''
                ? Number(formData.transferredStudents)
                : null,
            formOfEducation: formData.formOfEducation || null,
            shouldBeExpelled: Number(formData.shouldBeExpelled),
            averageMark: String(formData.averageMark),
            semesterEnum: formData.semesterEnum || null,
            groupAdmin: formData.adminId
                ? { id: formData.adminId }
                : null
        };

        try {
            if (editData) {
                await api.put('/study-groups/' + editData.id, payload);
                dispatch(showNotification({
                    message: 'Группа успешно обновлена',
                    severity: 'success'
                }));
            } else {
                await api.post('/study-groups', payload);
                dispatch(showNotification({
                    message: 'Группа успешно создана',
                    severity: 'success'
                }));
            }

            dispatch(fetchGroups());
            onClose();
        } catch (error) {
            dispatch(showNotification({
                message: 'Ошибка: ' + apiErrorMessage(error),
                severity: 'error'
            }));
        }
    };

    return (
        <Dialog open={open} onClose={onClose} maxWidth="sm" fullWidth>
            <DialogTitle>
                {editData ? 'Редактировать группу' : 'Создать группу'}
            </DialogTitle>

            <form onSubmit={handleSubmit}>
                <DialogContent
                    sx={{
                        display: 'flex',
                        flexDirection: 'column',
                        gap: 2,
                        pt: 2
                    }}
                >
                    <TextField
                        label="Название"
                        required
                        value={formData.name}
                        onChange={e =>
                            setFormData({
                                ...formData,
                                name: e.target.value
                            })
                        }
                    />

                    <TextField
                        label="Год набора"
                        type="number"
                        required
                        slotProps={{ htmlInput: { min: 1900, max: 2200, step: 1 } }}
                        value={formData.admissionYear}
                        onChange={event => setFormData({ ...formData, admissionYear: event.target.value })}
                    />
                    {formData.formOfEducation !== 'DISTANCE_EDUCATION' && <TextField
                        label="Код кампуса"
                        required
                        helperText="Латинские буквы, цифры или дефис. Например, KRON."
                        slotProps={{ htmlInput: { maxLength: 24 } }}
                        value={formData.campusCode}
                        onChange={event => setFormData({ ...formData, campusCode: event.target.value })}
                    />}
                    <TextField
                        label="Координата X"
                        required
                        slotProps={{ htmlInput: { step: 1 } }}
                        value={formData.coordinates.x}
                        onChange={e =>
                            setFormData({
                                ...formData,
                                coordinates: {
                                    ...formData.coordinates,
                                    x: e.target.value
                                }
                            })
                        }
                    />

                    <TextField
                        label="Координата Y"
                        required
                        slotProps={{ htmlInput: { step: 1 } }}
                        value={formData.coordinates.y}
                        onChange={e =>
                            setFormData({
                                ...formData,
                                coordinates: {
                                    ...formData.coordinates,
                                    y: e.target.value
                                }
                            })
                        }
                    />

                    <TextField
                        label="Количество студентов"
                        slotProps={{ htmlInput: { min: 1, step: 1 } }}
                        value={formData.studentsCount}
                        onChange={e =>
                            setFormData({
                                ...formData,
                                studentsCount: e.target.value
                            })
                        }
                    />

                    <TextField
                        label="Отчисленные студенты (>0)"
                        required
                        slotProps={{ htmlInput: { min: 1, step: 1 } }}
                        value={formData.expelledStudents}
                        onChange={e =>
                            setFormData({
                                ...formData,
                                expelledStudents: e.target.value
                            })
                        }
                    />

                    <TextField
                        label="Переведенные студенты"
                        type="number"
                        slotProps={{ htmlInput: { min: 1, step: 1 } }}
                        value={formData.transferredStudents}
                        onChange={e =>
                            setFormData({
                                ...formData,
                                transferredStudents: e.target.value
                            })
                        }
                    />

                    <FormControl required>
                        <InputLabel>Форма обучения</InputLabel>
                        <Select
                            value={formData.formOfEducation}
                            label="Форма обучения"
                            onChange={e =>
                                setFormData({
                                    ...formData,
                                    formOfEducation: e.target.value
                                })
                            }
                        >
                            <MenuItem value=""><em>Нет</em></MenuItem>
                            <MenuItem value="DISTANCE_EDUCATION">DISTANCE_EDUCATION</MenuItem>
                            <MenuItem value="FULL_TIME_EDUCATION">FULL_TIME_EDUCATION</MenuItem>
                            <MenuItem value="EVENING_CLASSES">EVENING_CLASSES</MenuItem>
                        </Select>
                    </FormControl>

                    <TextField
                        label="Студенты к отчислению (>0)"
                        type="number"
                        required
                        slotProps={{ htmlInput: { min: 1, step: 1 } }}
                        value={formData.shouldBeExpelled}
                        onChange={e =>
                            setFormData({
                                ...formData,
                                shouldBeExpelled: e.target.value
                            })
                        }
                    />

                    <TextField
                        label="Средний балл (>0)"
                        required
                        slotProps={{ htmlInput: { min: 1, step: 1 } }}
                        value={formData.averageMark}
                        onChange={e =>
                            setFormData({
                                ...formData,
                                averageMark: e.target.value
                            })
                        }
                    />

                    <FormControl required>
                        <InputLabel>Семестр</InputLabel>
                        <Select
                            value={formData.semesterEnum}
                            label="Семестр"
                            onChange={e =>
                                setFormData({
                                    ...formData,
                                    semesterEnum: e.target.value
                                })
                            }
                        >
                            <MenuItem value=""><em>Нет</em></MenuItem>
                            <MenuItem value="SECOND">SECOND</MenuItem>
                            <MenuItem value="FIFTH">FIFTH</MenuItem>
                            <MenuItem value="EIGHTH">EIGHTH</MenuItem>
                        </Select>
                    </FormControl>

                    <FormControl>
                        <InputLabel>Ответственный</InputLabel>
                        <Select
                            value={formData.adminId}
                            label="Ответственный"
                            onChange={e =>
                                setFormData({
                                    ...formData,
                                    adminId: e.target.value
                                })
                            }
                        >
                            <MenuItem value=""><em>Нет</em></MenuItem>
                            {persons.map(person => (
                                <MenuItem key={person.id} value={person.id}>
                                    {person.name} (ID: {person.id})
                                </MenuItem>
                            ))}
                        </Select>
                    </FormControl>
                </DialogContent>

                <DialogActions>
                    <Button onClick={onClose}>Отмена</Button>
                    <Button variant="contained" type="submit">Сохранить</Button>
                </DialogActions>
            </form>
        </Dialog>
    );
};

export default GroupModal;
