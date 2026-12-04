import React, {useCallback, useEffect, useState} from 'react';
import {useParams} from 'react-router-dom';
import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  List,
  ListItem,
  ListItemText,
  FormControl,
  IconButton,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Stack,
  TextField,
  Typography,
} from '@mui/material';
import storyMapService, {
  StoryMap,
  StoryMapChangeHistory,
  StoryMapActivityNode,
  StoryMapStatus,
  StoryMapReleaseSliceNode,
  StoryMapTaskNode,
  StoryMapTree,
} from '../../services/storyMapService';
import scrumTeamService, {ScrumTeam} from '../../services/scrumTeamService';
import backlogItemService, {BacklogItem} from '../../services/backlogItemService';
import personaService, {Persona} from '../../services/personaService';
import {useAuth} from '../../contexts/AuthContext';

const STATUS_OPTIONS: { value: StoryMapStatus; label: string }[] = [
  {value: 'DRAFT', label: '下書き'},
  {value: 'IN_PROGRESS', label: '編集中'},
  {value: 'PUBLISHED', label: '公開'},
];

const errorMessage = (err: unknown): string => {
  const anyErr = err as { response?: { data?: { detail?: string } }; message?: string };
  return anyErr?.response?.data?.detail ?? anyErr?.message ?? 'エラーが発生しました';
};

const swapped = <T, >(items: T[], index: number, delta: number): T[] => {
  const next = [...items];
  const target = index + delta;
  [next[index], next[target]] = [next[target], next[index]];
  return next;
};

/**
 * ユーザーストーリーマップ画面（SCR-007、UC-BL-023 第1段・第2段）。
 * Activity → Task → Story（バックログ項目への参照）のボードを表示し、
 * チームメンバーは追加・編集・削除・並べ替えができる。
 */
const StoryMapBoard: React.FC = () => {
  const {productId, scrumTeamId} = useParams<{ productId: string; scrumTeamId: string }>();
  const {employeeId} = useAuth();
  const actor = employeeId ?? '';

  const [team, setTeam] = useState<ScrumTeam | null>(null);
  const [items, setItems] = useState<BacklogItem[]>([]);
  const [maps, setMaps] = useState<StoryMap[]>([]);
  const [selectedMapId, setSelectedMapId] = useState<string>('');
  const [historyOpen, setHistoryOpen] = useState(false);
  const [versions, setVersions] = useState<StoryMap[]>([]);
  const [histories, setHistories] = useState<StoryMapChangeHistory[]>([]);
  const [tree, setTree] = useState<StoryMapTree | null>(null);
  const [personas, setPersonas] = useState<Persona[]>([]);
  const [personaToAdd, setPersonaToAdd] = useState('');
  const [error, setError] = useState<string | null>(null);

  const [mapDialogOpen, setMapDialogOpen] = useState(false);
  const [mapName, setMapName] = useState('');
  const [mapDescription, setMapDescription] = useState('');
  const [mapStatus, setMapStatus] = useState<StoryMapStatus>('DRAFT');
  const [editingMap, setEditingMap] = useState(false);

  const [activityDialogOpen, setActivityDialogOpen] = useState(false);
  const [activityName, setActivityName] = useState('');
  const [activityDescription, setActivityDescription] = useState('');
  const [editingActivityId, setEditingActivityId] = useState<string | null>(null);
  const [activityPersonaId, setActivityPersonaId] = useState('');

  const [taskDialogOpen, setTaskDialogOpen] = useState(false);
  const [taskName, setTaskName] = useState('');
  const [taskDescription, setTaskDescription] = useState('');
  const [taskExpectedOutcome, setTaskExpectedOutcome] = useState('');
  const [taskPainPoint, setTaskPainPoint] = useState('');
  const [taskOpportunity, setTaskOpportunity] = useState('');
  const [taskActivityId, setTaskActivityId] = useState('');
  const [editingTaskId, setEditingTaskId] = useState<string | null>(null);

  const [placeTaskId, setPlaceTaskId] = useState<string | null>(null);
  const [placeItemId, setPlaceItemId] = useState('');

  const [sliceDialogOpen, setSliceDialogOpen] = useState(false);
  const [sliceName, setSliceName] = useState('');
  const [sliceDescription, setSliceDescription] = useState('');
  const [editingSliceId, setEditingSliceId] = useState<string | null>(null);
  const [assignItemBySlice, setAssignItemBySlice] = useState<Record<string, string>>({});
  const [moveTargetByAssignment, setMoveTargetByAssignment] = useState<Record<string, string>>({});

  const canEdit =
    !!team &&
    !!actor &&
    (team.poEmployeeId === actor ||
      team.smEmployeeId === actor ||
      (team.memberEmployeeIds ?? []).includes(actor));

  const isPo = !!team && !!actor && team.poEmployeeId === actor;
  const canEditCurrentMap = canEdit && tree?.status !== 'PUBLISHED';

  const loadTree = useCallback(
    async (mapId: string) => {
      const loaded = await storyMapService.getStoryMapTree(mapId, actor);
      setTree(loaded);
      try {
        const loadedVersions = await storyMapService.getStoryMapVersions(mapId, actor);
        setVersions(Array.isArray(loadedVersions) ? loadedVersions : []);
      } catch {
        setVersions([]);
      }
    },
    [actor],
  );

  const loadMaps = useCallback(
    async (selectId?: string) => {
      const loaded = await storyMapService.listStoryMaps(scrumTeamId ?? '', actor);
      setMaps(loaded);
      const target = selectId ?? (loaded.length > 0 ? loaded[0].id : '');
      setSelectedMapId(target);
      if (target) {
        await loadTree(target);
      } else {
        setTree(null);
      }
    },
    [actor, loadTree, scrumTeamId],
  );

  useEffect(() => {
    if (!productId || !scrumTeamId || !actor) {
      return;
    }
    Promise.resolve()
      .then(async () => {
        const [loadedTeam, loadedItems] = await Promise.all([
          scrumTeamService.getScrumTeamById(productId, scrumTeamId),
          backlogItemService.getBacklogItemsByTeam(scrumTeamId),
        ]);
        setTeam(loadedTeam);
        setItems(loadedItems);
        await loadMaps();
      })
      .catch((err) => setError(errorMessage(err)));
  }, [actor, loadMaps, productId, scrumTeamId]);

  useEffect(() => {
    if (!actor) {
      return;
    }
    Promise.resolve()
      .then(() => personaService.getPersonas())
      .then((loaded) => setPersonas(loaded))
      .catch(() => setPersonas([]));
  }, [actor]);

  const runMutation = async (operation: () => Promise<void>) => {
    try {
      setError(null);
      await operation();
    } catch (err) {
      setError(errorMessage(err));
    }
  };

  const reloadTree = async () => {
    if (selectedMapId) {
      await loadTree(selectedMapId);
    }
  };

  const handleSelectMap = async (mapId: string) => {
    setSelectedMapId(mapId);
    await runMutation(async () => loadTree(mapId));
  };

  const publishMap = async () => {
    if (!tree) {
      return;
    }
    await runMutation(async () => {
      await storyMapService.publishStoryMap(tree.id, actor);
      await loadMaps(tree.id);
    });
  };

  const createVersion = async () => {
    if (!tree) {
      return;
    }
    await runMutation(async () => {
      const created = await storyMapService.createStoryMapVersion(tree.id, actor);
      await loadMaps(created.id);
    });
  };

  const openCreateMap = () => {
    setEditingMap(false);
    setMapName('');
    setMapDescription('');
    setMapStatus('DRAFT');
    setMapDialogOpen(true);
  };

  const openEditMap = () => {
    if (!tree) return;
    setEditingMap(true);
    setMapName(tree.mapName);
    setMapDescription(tree.description ?? '');
    setMapStatus(tree.status);
    setMapDialogOpen(true);
  };

  const submitMap = async () => {
    await runMutation(async () => {
      if (editingMap && tree) {
        const updated = await storyMapService.updateStoryMap(tree.id, {
          mapName,
          description: mapDescription || null,
          status: mapStatus,
          actorEmployeeId: actor,
        });
        setTree(updated);
        setMaps((prev) => prev.map((m) => (m.id === updated.id ? {...m, mapName: updated.mapName, status: updated.status, statusLabel: updated.statusLabel} : m)));
      } else {
        const created = await storyMapService.createStoryMap({
          scrumTeamId: scrumTeamId ?? '',
          productId: productId ?? '',
          mapName,
          description: mapDescription || null,
          actorEmployeeId: actor,
        });
        await loadMaps(created.id);
      }
      setMapDialogOpen(false);
    });
  };

  const deleteMap = async () => {
    if (!tree) return;
    await runMutation(async () => {
      await storyMapService.deleteStoryMap(tree.id, actor);
      await loadMaps();
    });
  };

  const personaName = (personaId: string): string =>
    personas.find((persona) => String(persona.id) === personaId)?.name ?? personaId;

  const addMapPersona = async () => {
    if (!tree || !personaToAdd) return;
    await runMutation(async () => {
      const updated = await storyMapService.setPersona(tree.id, personaToAdd, actor);
      setTree(updated);
      setPersonaToAdd('');
    });
  };

  const removeMapPersona = async (personaId: string) => {
    if (!tree) return;
    await runMutation(async () => {
      const updated = await storyMapService.removePersona(tree.id, personaId, actor);
      setTree(updated);
    });
  };

  const openAddActivity = () => {
    setEditingActivityId(null);
    setActivityName('');
    setActivityDescription('');
    setActivityPersonaId('');
    setActivityDialogOpen(true);
  };

  const openEditActivity = (activity: StoryMapActivityNode) => {
    setEditingActivityId(activity.id);
    setActivityName(activity.name);
    setActivityDescription(activity.description ?? '');
    setActivityPersonaId(activity.personaId ?? '');
    setActivityDialogOpen(true);
  };

  const submitActivity = async () => {
    if (!tree) return;
    await runMutation(async () => {
      if (editingActivityId) {
        await storyMapService.updateActivity(editingActivityId, {
          name: activityName,
          description: activityDescription || null,
          personaId: activityPersonaId || null,
          actorEmployeeId: actor,
        });
      } else {
        await storyMapService.addActivity(tree.id, {
          name: activityName,
          description: activityDescription || null,
          personaId: activityPersonaId || null,
          actorEmployeeId: actor,
        });
      }
      await reloadTree();
      setActivityDialogOpen(false);
    });
  };

  const deleteActivity = async (activityId: string) => {
    await runMutation(async () => {
      await storyMapService.deleteActivity(activityId, actor);
      await reloadTree();
    });
  };

  const moveActivity = async (index: number, delta: number) => {
    if (!tree) return;
    const reordered = swapped(tree.activities, index, delta);
    await runMutation(async () => {
      const updated = await storyMapService.reorderActivities(
        tree.id,
        reordered.map((a) => a.id),
        actor,
      );
      setTree(updated);
    });
  };

  const openAddTask = (activityId: string) => {
    setEditingTaskId(null);
    setTaskActivityId(activityId);
    setTaskName('');
    setTaskDescription('');
    setTaskExpectedOutcome('');
    setTaskPainPoint('');
    setTaskOpportunity('');
    setTaskDialogOpen(true);
  };

  const openEditTask = (activityId: string, task: StoryMapTaskNode) => {
    setEditingTaskId(task.id);
    setTaskActivityId(activityId);
    setTaskName(task.name);
    setTaskDescription(task.description ?? '');
    setTaskExpectedOutcome(task.expectedOutcome ?? '');
    setTaskPainPoint(task.painPoint ?? '');
    setTaskOpportunity(task.opportunity ?? '');
    setTaskDialogOpen(true);
  };

  const submitTask = async () => {
    await runMutation(async () => {
      const fields = {
        name: taskName,
        description: taskDescription || null,
        expectedOutcome: taskExpectedOutcome || null,
        painPoint: taskPainPoint || null,
        opportunity: taskOpportunity || null,
        actorEmployeeId: actor,
      };
      if (editingTaskId) {
        await storyMapService.updateTask(editingTaskId, {...fields, activityId: taskActivityId});
      } else {
        await storyMapService.addTask(taskActivityId, fields);
      }
      await reloadTree();
      setTaskDialogOpen(false);
    });
  };

  const deleteTask = async (taskId: string) => {
    await runMutation(async () => {
      await storyMapService.deleteTask(taskId, actor);
      await reloadTree();
    });
  };

  const moveTask = async (activity: StoryMapActivityNode, index: number, delta: number) => {
    const reordered = swapped(activity.tasks, index, delta);
    await runMutation(async () => {
      const updated = await storyMapService.reorderTasks(
        activity.id,
        reordered.map((t) => t.id),
        actor,
      );
      setTree(updated);
    });
  };

  const submitPlaceStory = async () => {
    if (!placeTaskId || !placeItemId) return;
    await runMutation(async () => {
      const updated = await storyMapService.placeStory(placeTaskId, placeItemId, actor);
      setTree(updated);
      setPlaceTaskId(null);
      setPlaceItemId('');
    });
  };

  const moveStoryToTask = async (placementId: string, targetTaskId: string) => {
    await runMutation(async () => {
      const updated = await storyMapService.moveStory(placementId, targetTaskId, actor);
      setTree(updated);
    });
  };

  const removeStory = async (placementId: string) => {
    await runMutation(async () => {
      await storyMapService.removeStory(placementId, actor);
      await reloadTree();
    });
  };

  const moveStory = async (task: StoryMapTaskNode, index: number, delta: number) => {
    const reordered = swapped(task.stories, index, delta);
    await runMutation(async () => {
      const updated = await storyMapService.reorderStories(
        task.id,
        reordered.map((s) => s.placementId),
        actor,
      );
      setTree(updated);
    });
  };

  const openAddSlice = () => {
    setEditingSliceId(null);
    setSliceName('');
    setSliceDescription('');
    setSliceDialogOpen(true);
  };

  const openEditSlice = (slice: StoryMapReleaseSliceNode) => {
    setEditingSliceId(slice.id);
    setSliceName(slice.name);
    setSliceDescription(slice.description ?? '');
    setSliceDialogOpen(true);
  };

  const submitSlice = async () => {
    if (!tree) return;
    await runMutation(async () => {
      if (editingSliceId) {
        await storyMapService.updateReleaseSlice(editingSliceId, {
          name: sliceName,
          description: sliceDescription || null,
          actorEmployeeId: actor,
        });
      } else {
        await storyMapService.addReleaseSlice(tree.id, {
          name: sliceName,
          description: sliceDescription || null,
          actorEmployeeId: actor,
        });
      }
      await reloadTree();
      setSliceDialogOpen(false);
    });
  };

  const deleteSlice = async (sliceId: string) => {
    await runMutation(async () => {
      await storyMapService.deleteReleaseSlice(sliceId, actor);
      await reloadTree();
    });
  };

  const moveSlice = async (index: number, delta: number) => {
    if (!tree) return;
    const reordered = swapped(tree.releaseSlices ?? [], index, delta);
    await runMutation(async () => {
      const updated = await storyMapService.reorderReleaseSlices(
        tree.id,
        reordered.map((slice) => slice.id),
        actor,
      );
      setTree(updated);
    });
  };

  const assignStoryToSlice = async (sliceId: string) => {
    const backlogItemId = assignItemBySlice[sliceId];
    if (!backlogItemId) return;
    await runMutation(async () => {
      const updated = await storyMapService.assignStoryToSlice(sliceId, backlogItemId, actor);
      setTree(updated);
      setAssignItemBySlice((prev) => ({...prev, [sliceId]: ''}));
    });
  };

  const moveAssignmentToSlice = async (assignmentId: string, targetSliceId: string) => {
    await runMutation(async () => {
      const updated = await storyMapService.moveAssignment(assignmentId, targetSliceId, actor);
      setTree(updated);
    });
  };

  const removeAssignment = async (assignmentId: string) => {
    await runMutation(async () => {
      await storyMapService.removeAssignment(assignmentId, actor);
      await reloadTree();
    });
  };

  const placedStories = (tree?.activities ?? [])
    .flatMap((activity) => activity.tasks.flatMap((task) => task.stories))
    .filter(
      (story, index, stories) =>
        stories.findIndex((s) => s.backlogItemId === story.backlogItemId) === index,
    );

  const allTasks = (tree?.activities ?? []).flatMap((activity) =>
    activity.tasks.map((task) => ({activity, task})),
  );

  const openHistory = () => {
    if (!selectedMapId) return;
    storyMapService
      .getChangeHistories(selectedMapId, actor)
      .then((list) => {
        setHistories(list);
        setHistoryOpen(true);
      })
      .catch((err) => setError(errorMessage(err)));
  };

  return (
    <Box>
      <Typography variant="h5" gutterBottom>
        ユーザーストーリーマップ
      </Typography>
      {error && (
        <Alert severity="error" sx={{mb: 2}} onClose={() => setError(null)}>
          {error}
        </Alert>
      )}
      <Stack direction="row" spacing={2} alignItems="center" sx={{mb: 2}}>
        <FormControl sx={{minWidth: 240}} size="small">
          <InputLabel id="story-map-select-label">Story Map</InputLabel>
          <Select
            labelId="story-map-select-label"
            label="Story Map"
            value={selectedMapId}
            onChange={(e) => handleSelectMap(e.target.value)}
          >
            {maps.map((map) => (
              <MenuItem key={map.id} value={map.id}>
                {map.mapName}（{map.statusLabel}）
              </MenuItem>
            ))}
          </Select>
        </FormControl>
        {canEdit && (
          <Button variant="contained" onClick={openCreateMap}>
            マップを作成
          </Button>
        )}
        {canEditCurrentMap && tree && (
          <>
            <Button variant="outlined" onClick={openEditMap}>
              マップを編集
            </Button>
            <Button variant="outlined" color="error" onClick={deleteMap}>
              マップを削除
            </Button>
            <Button variant="outlined" onClick={openAddActivity}>
              Activityを追加
            </Button>
          </>
        )}
      
        {tree && (
          <Button variant="outlined" onClick={openHistory}>
            変更履歴
          </Button>
        )}
        {tree?.mapVersion && <Chip label={`バージョン ${tree.mapVersion}`} size="small" />}
        {isPo && tree && tree.status !== 'PUBLISHED' && (
          <Button variant="contained" onClick={publishMap}>
            公開
          </Button>
        )}
        {canEdit && tree && tree.status === 'PUBLISHED' && (
          <Button variant="contained" onClick={createVersion}>
            新しいバージョンを作成
          </Button>
        )}
        {versions.length > 1 && (
          <FormControl sx={{minWidth: 180}} size="small">
            <InputLabel id="story-map-version-label">バージョン</InputLabel>
            <Select
              labelId="story-map-version-label"
              label="バージョン"
              value={tree?.id ?? ''}
              onChange={(e) => handleSelectMap(e.target.value)}
            >
              {versions.map((version) => (
                <MenuItem key={version.id} value={version.id}>
                  バージョン {version.mapVersion ?? '-'}（{version.statusLabel}）
                </MenuItem>
              ))}
            </Select>
          </FormControl>
        )}
      </Stack>

      <Dialog open={historyOpen} onClose={() => setHistoryOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>変更履歴</DialogTitle>
        <DialogContent>
          {histories.length === 0 ? (
            <Typography variant="body2" color="text.secondary">
              変更履歴はありません
            </Typography>
          ) : (
            <List>
              {histories.map((history) => (
                <ListItem key={history.id} alignItems="flex-start">
                  <ListItemText
                    primary={history.changeContent ?? ''}
                    secondary={`${new Date(history.changedAt).toLocaleString('ja-JP')}・${history.changeTypeLabel}${history.targetEntityLabel ? `・${history.targetEntityLabel}` : ''}・変更者 ${history.changedById}`}
                  />
                </ListItem>
              ))}
            </List>
          )}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setHistoryOpen(false)}>閉じる</Button>
        </DialogActions>
      </Dialog>

      {tree && (
        <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" sx={{mb: 2}}>
          <Typography variant="body2">対象Persona：</Typography>
          {(tree.personaIds ?? []).map((personaId) => (
            <Chip
              key={personaId}
              size="small"
              label={personaName(personaId)}
              onDelete={canEditCurrentMap ? () => removeMapPersona(personaId) : undefined}
            />
          ))}
          {(tree.personaIds ?? []).length === 0 && (
            <Typography variant="body2" color="text.secondary">
              未設定
            </Typography>
          )}
          {canEditCurrentMap && (
            <>
              <FormControl size="small" sx={{minWidth: 200}}>
                <InputLabel id="map-persona-label">追加するPersona</InputLabel>
                <Select
                  labelId="map-persona-label"
                  label="追加するPersona"
                  value={personaToAdd}
                  onChange={(e) => setPersonaToAdd(e.target.value)}
                >
                  {personas
                    .filter((persona) => !(tree.personaIds ?? []).includes(String(persona.id)))
                    .map((persona) => (
                      <MenuItem key={persona.id} value={String(persona.id)}>
                        {persona.name}
                      </MenuItem>
                    ))}
                </Select>
              </FormControl>
              <Button variant="outlined" onClick={addMapPersona} disabled={!personaToAdd}>
                Personaを設定
              </Button>
            </>
          )}
        </Stack>
      )}

      {tree && (
        <Box sx={{display: 'flex', gap: 2, overflowX: 'auto', pb: 2}}>
          {tree.activities.map((activity, activityIndex) => (
            <Paper key={activity.id} sx={{minWidth: 300, p: 2}} variant="outlined">
              <Stack direction="row" alignItems="center" spacing={0.5}>
                <Typography variant="h6" sx={{flexGrow: 1}}>
                  {activity.name}
                </Typography>
                {canEditCurrentMap && (
                  <>
                    <IconButton
                      size="small"
                      aria-label={`Activity ${activity.name} を左へ`}
                      disabled={activityIndex === 0}
                      onClick={() => moveActivity(activityIndex, -1)}
                    >
                      ←
                    </IconButton>
                    <IconButton
                      size="small"
                      aria-label={`Activity ${activity.name} を右へ`}
                      disabled={activityIndex === tree.activities.length - 1}
                      onClick={() => moveActivity(activityIndex, 1)}
                    >
                      →
                    </IconButton>
                    <Button size="small" onClick={() => openEditActivity(activity)}>
                      編集
                    </Button>
                    <Button size="small" color="error" onClick={() => deleteActivity(activity.id)}>
                      削除
                    </Button>
                  </>
                )}
              </Stack>
              {activity.description && (
                <Typography variant="body2" color="text.secondary">
                  {activity.description}
                </Typography>
              )}
              {activity.personaId && (
                <Box sx={{mt: 0.5}}>
                  <Chip size="small" label={`Persona: ${personaName(activity.personaId)}`} />
                </Box>
              )}
              <Stack spacing={2} sx={{mt: 1}}>
                {activity.tasks.map((task, taskIndex) => (
                  <Paper key={task.id} sx={{p: 1.5, bgcolor: 'action.hover'}} variant="outlined">
                    <Stack direction="row" alignItems="center" spacing={0.5}>
                      <Typography variant="subtitle1" sx={{flexGrow: 1}}>
                        {task.name}
                      </Typography>
                      {canEditCurrentMap && (
                        <>
                          <IconButton
                            size="small"
                            aria-label={`Task ${task.name} を上へ`}
                            disabled={taskIndex === 0}
                            onClick={() => moveTask(activity, taskIndex, -1)}
                          >
                            ↑
                          </IconButton>
                          <IconButton
                            size="small"
                            aria-label={`Task ${task.name} を下へ`}
                            disabled={taskIndex === activity.tasks.length - 1}
                            onClick={() => moveTask(activity, taskIndex, 1)}
                          >
                            ↓
                          </IconButton>
                          <Button size="small" onClick={() => openEditTask(activity.id, task)}>
                            編集
                          </Button>
                          <Button size="small" color="error" onClick={() => deleteTask(task.id)}>
                            削除
                          </Button>
                        </>
                      )}
                    </Stack>
                    <Stack spacing={1} sx={{mt: 1}}>
                      {task.stories.map((story, storyIndex) => (
                        <Paper key={story.placementId} sx={{p: 1}}>
                          <Typography variant="body2">{story.title}</Typography>
                          <Stack direction="row" spacing={0.5} alignItems="center" sx={{mt: 0.5}}>
                            <Chip size="small" label={story.statusLabel} />
                            {story.storyPoint != null && (
                              <Chip size="small" label={`SP ${story.storyPoint}`} />
                            )}
                          </Stack>
                          {canEditCurrentMap && (
                            <Stack direction="row" spacing={0.5} alignItems="center" sx={{mt: 0.5}}>
                              <IconButton
                                size="small"
                                aria-label={`Story ${story.title} を上へ`}
                                disabled={storyIndex === 0}
                                onClick={() => moveStory(task, storyIndex, -1)}
                              >
                                ↑
                              </IconButton>
                              <IconButton
                                size="small"
                                aria-label={`Story ${story.title} を下へ`}
                                disabled={storyIndex === task.stories.length - 1}
                                onClick={() => moveStory(task, storyIndex, 1)}
                              >
                                ↓
                              </IconButton>
                              <FormControl size="small" sx={{minWidth: 140}}>
                                <Select
                                  aria-label={`Story ${story.title} の移動先Task`}
                                  value={task.id}
                                  onChange={(e) => moveStoryToTask(story.placementId, e.target.value)}
                                >
                                  {allTasks.map(({activity: a, task: t}) => (
                                    <MenuItem key={t.id} value={t.id}>
                                      {a.name}／{t.name}
                                    </MenuItem>
                                  ))}
                                </Select>
                              </FormControl>
                              <Button
                                size="small"
                                color="error"
                                onClick={() => removeStory(story.placementId)}
                              >
                                配置を削除
                              </Button>
                            </Stack>
                          )}
                        </Paper>
                      ))}
                    </Stack>
                    {canEditCurrentMap && (
                      <Button size="small" sx={{mt: 1}} onClick={() => setPlaceTaskId(task.id)}>
                        Storyを配置
                      </Button>
                    )}
                  </Paper>
                ))}
              </Stack>
              {canEditCurrentMap && (
                <Button size="small" sx={{mt: 1}} onClick={() => openAddTask(activity.id)}>
                  Taskを追加
                </Button>
              )}
            </Paper>
          ))}
        </Box>
      )}
      {tree && (
        <Box sx={{mt: 3}}>
          <Stack direction="row" alignItems="center" spacing={2} sx={{mb: 1}}>
            <Typography variant="h6" sx={{flexGrow: 1}}>
              Release Slice
            </Typography>
            {canEditCurrentMap && (
              <Button variant="outlined" onClick={openAddSlice}>
                Sliceを追加
              </Button>
            )}
          </Stack>
          <Stack spacing={2}>
            {(tree.releaseSlices ?? []).map((slice, sliceIndex) => (
              <Paper key={slice.id} sx={{p: 2}} variant="outlined">
                <Stack direction="row" alignItems="center" spacing={0.5}>
                  <Typography variant="subtitle1" sx={{flexGrow: 1}}>
                    {slice.name}
                  </Typography>
                  <Chip size="small" label={`Story ${slice.storyCount}件`} />
                  <Chip size="small" label={`合計 ${slice.totalStoryPoints} pt`} />
                  {canEditCurrentMap && (
                    <>
                      <IconButton
                        size="small"
                        aria-label={`Slice ${slice.name} を上へ`}
                        disabled={sliceIndex === 0}
                        onClick={() => moveSlice(sliceIndex, -1)}
                      >
                        ↑
                      </IconButton>
                      <IconButton
                        size="small"
                        aria-label={`Slice ${slice.name} を下へ`}
                        disabled={sliceIndex === (tree.releaseSlices ?? []).length - 1}
                        onClick={() => moveSlice(sliceIndex, 1)}
                      >
                        ↓
                      </IconButton>
                      <Button size="small" onClick={() => openEditSlice(slice)}>
                        編集
                      </Button>
                      <Button size="small" color="error" onClick={() => deleteSlice(slice.id)}>
                        削除
                      </Button>
                    </>
                  )}
                </Stack>
                {slice.description && (
                  <Typography variant="body2" color="text.secondary">
                    {slice.description}
                  </Typography>
                )}
                <Stack spacing={1} sx={{mt: 1}}>
                  {slice.stories.map((story) => (
                    <Paper key={story.assignmentId} sx={{p: 1}}>
                      <Typography variant="body2">{story.title}</Typography>
                      <Stack direction="row" spacing={0.5} alignItems="center" sx={{mt: 0.5}}>
                        <Chip size="small" label={story.statusLabel} />
                        {story.storyPoint != null && (
                          <Chip size="small" label={`SP ${story.storyPoint}`} />
                        )}
                      </Stack>
                      {canEditCurrentMap && (
                        <Stack direction="row" spacing={0.5} alignItems="center" sx={{mt: 0.5}}>
                          <FormControl size="small" sx={{minWidth: 160}}>
                            <Select
                              aria-label={`Story ${story.title} の移動先Slice`}
                              value={moveTargetByAssignment[story.assignmentId] ?? slice.id}
                              onChange={(e) => {
                                setMoveTargetByAssignment((prev) => ({
                                  ...prev,
                                  [story.assignmentId]: e.target.value,
                                }));
                                moveAssignmentToSlice(story.assignmentId, e.target.value);
                              }}
                            >
                              {(tree.releaseSlices ?? []).map((target) => (
                                <MenuItem key={target.id} value={target.id}>
                                  {target.name}
                                </MenuItem>
                              ))}
                            </Select>
                          </FormControl>
                          <Button
                            size="small"
                            color="error"
                            onClick={() => removeAssignment(story.assignmentId)}
                          >
                            割り当てを解除
                          </Button>
                        </Stack>
                      )}
                    </Paper>
                  ))}
                </Stack>
                {canEditCurrentMap && (
                  <Stack direction="row" spacing={1} alignItems="center" sx={{mt: 1}}>
                    <FormControl size="small" sx={{minWidth: 220}}>
                      <InputLabel id={`assign-story-${slice.id}-label`}>割り当てるStory</InputLabel>
                      <Select
                        labelId={`assign-story-${slice.id}-label`}
                        label="割り当てるStory"
                        value={assignItemBySlice[slice.id] ?? ''}
                        onChange={(e) =>
                          setAssignItemBySlice((prev) => ({...prev, [slice.id]: e.target.value}))
                        }
                      >
                        {placedStories
                          .filter(
                            (story) =>
                              !slice.stories.some((s) => s.backlogItemId === story.backlogItemId),
                          )
                          .map((story) => (
                            <MenuItem key={story.backlogItemId} value={story.backlogItemId}>
                              {story.title}
                            </MenuItem>
                          ))}
                      </Select>
                    </FormControl>
                    <Button
                      variant="outlined"
                      onClick={() => assignStoryToSlice(slice.id)}
                      disabled={!assignItemBySlice[slice.id]}
                    >
                      割り当て
                    </Button>
                  </Stack>
                )}
              </Paper>
            ))}
          </Stack>
          {(tree.releaseSlices ?? []).length === 0 && (
            <Typography color="text.secondary">Release Sliceがまだありません。</Typography>
          )}
        </Box>
      )}

      {tree && tree.activities.length === 0 && (
        <Typography color="text.secondary">Activityがまだありません。</Typography>
      )}
      {!tree && maps.length === 0 && (
        <Typography color="text.secondary">Story Mapがまだありません。</Typography>
      )}

      <Dialog open={mapDialogOpen} onClose={() => setMapDialogOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>{editingMap ? 'マップを編集' : 'マップを作成'}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{mt: 1}}>
            <TextField
              label="マップ名"
              value={mapName}
              onChange={(e) => setMapName(e.target.value)}
              fullWidth
            />
            <TextField
              label="説明"
              value={mapDescription}
              onChange={(e) => setMapDescription(e.target.value)}
              fullWidth
              multiline
              minRows={2}
            />
            {editingMap && (
              <FormControl fullWidth>
                <InputLabel id="story-map-status-label">状態</InputLabel>
                <Select
                  labelId="story-map-status-label"
                  label="状態"
                  value={mapStatus}
                  onChange={(e) => setMapStatus(e.target.value as StoryMapStatus)}
                >
                  {STATUS_OPTIONS.map((option) => (
                    <MenuItem key={option.value} value={option.value}>
                      {option.label}
                    </MenuItem>
                  ))}
                </Select>
              </FormControl>
            )}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setMapDialogOpen(false)}>キャンセル</Button>
          <Button variant="contained" onClick={submitMap} disabled={!mapName}>
            保存
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog open={activityDialogOpen} onClose={() => setActivityDialogOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>{editingActivityId ? 'Activityを編集' : 'Activityを追加'}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{mt: 1}}>
            <TextField
              label="Activity名"
              value={activityName}
              onChange={(e) => setActivityName(e.target.value)}
              fullWidth
            />
            <TextField
              label="説明"
              value={activityDescription}
              onChange={(e) => setActivityDescription(e.target.value)}
              fullWidth
              multiline
              minRows={2}
            />
            <FormControl fullWidth>
              <InputLabel id="activity-persona-label">Persona</InputLabel>
              <Select
                labelId="activity-persona-label"
                label="Persona"
                value={activityPersonaId}
                onChange={(e) => setActivityPersonaId(e.target.value)}
              >
                <MenuItem value="">設定しない</MenuItem>
                {personas.map((persona) => (
                  <MenuItem key={persona.id} value={String(persona.id)}>
                    {persona.name}
                  </MenuItem>
                ))}
              </Select>
            </FormControl>
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setActivityDialogOpen(false)}>キャンセル</Button>
          <Button variant="contained" onClick={submitActivity} disabled={!activityName}>
            保存
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog open={taskDialogOpen} onClose={() => setTaskDialogOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>{editingTaskId ? 'Taskを編集' : 'Taskを追加'}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{mt: 1}}>
            <TextField
              label="Task名"
              value={taskName}
              onChange={(e) => setTaskName(e.target.value)}
              fullWidth
            />
            <TextField
              label="説明"
              value={taskDescription}
              onChange={(e) => setTaskDescription(e.target.value)}
              fullWidth
              multiline
              minRows={2}
            />
            <TextField
              label="期待する成果"
              value={taskExpectedOutcome}
              onChange={(e) => setTaskExpectedOutcome(e.target.value)}
              fullWidth
            />
            <TextField
              label="課題・ペインポイント"
              value={taskPainPoint}
              onChange={(e) => setTaskPainPoint(e.target.value)}
              fullWidth
            />
            <TextField
              label="機会"
              value={taskOpportunity}
              onChange={(e) => setTaskOpportunity(e.target.value)}
              fullWidth
            />
            {editingTaskId && tree && (
              <FormControl fullWidth>
                <InputLabel id="task-activity-label">所属Activity</InputLabel>
                <Select
                  labelId="task-activity-label"
                  label="所属Activity"
                  value={taskActivityId}
                  onChange={(e) => setTaskActivityId(e.target.value)}
                >
                  {tree.activities.map((activity) => (
                    <MenuItem key={activity.id} value={activity.id}>
                      {activity.name}
                    </MenuItem>
                  ))}
                </Select>
              </FormControl>
            )}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setTaskDialogOpen(false)}>キャンセル</Button>
          <Button variant="contained" onClick={submitTask} disabled={!taskName}>
            保存
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog open={sliceDialogOpen} onClose={() => setSliceDialogOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>{editingSliceId ? 'Sliceを編集' : 'Sliceを追加'}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{mt: 1}}>
            <TextField
              label="Slice名"
              value={sliceName}
              onChange={(e) => setSliceName(e.target.value)}
              fullWidth
            />
            <TextField
              label="説明"
              value={sliceDescription}
              onChange={(e) => setSliceDescription(e.target.value)}
              fullWidth
              multiline
              minRows={2}
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setSliceDialogOpen(false)}>キャンセル</Button>
          <Button variant="contained" onClick={submitSlice} disabled={!sliceName}>
            保存
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog open={placeTaskId !== null} onClose={() => setPlaceTaskId(null)} fullWidth maxWidth="sm">
        <DialogTitle>Storyを配置</DialogTitle>
        <DialogContent>
          <FormControl fullWidth sx={{mt: 1}}>
            <InputLabel id="place-story-label">バックログ項目</InputLabel>
            <Select
              labelId="place-story-label"
              label="バックログ項目"
              value={placeItemId}
              onChange={(e) => setPlaceItemId(e.target.value)}
            >
              {items.map((item) => (
                <MenuItem key={item.id} value={item.id}>
                  {item.title}
                </MenuItem>
              ))}
            </Select>
          </FormControl>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setPlaceTaskId(null)}>キャンセル</Button>
          <Button variant="contained" onClick={submitPlaceStory} disabled={!placeItemId}>
            配置する
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
};

export default StoryMapBoard;
