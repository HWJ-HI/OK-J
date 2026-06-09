async function api(path, options = {}) {
    const res = await fetch(path, {
        credentials: 'same-origin',
        cache: 'no-store',
        headers: {'Content-Type': 'application/json', ...(options.headers || {})},
        ...options
    });
    if (res.status === 401) {
        location.href = '/login';
        throw new Error('未登录');
    }
    const data = res.headers.get('content-type')?.includes('json') ? await res.json() : null;
    if (!res.ok) {
        throw new Error(data?.error || '请求失败');
    }
    return data;
}

function timelinessLabel(status) {
    return {OVERDUE: '逾期', ON_TIME: '按期', AHEAD: '提前', PENDING: '进行中'}[status] || status;
}

function timelinessClass(status) {
    return {OVERDUE: 'overdue', ON_TIME: 'on-time', AHEAD: 'ahead', PENDING: 'pending'}[status] || '';
}

function daysUntil(dateStr) {
    if (!dateStr) return null;
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    const target = new Date(dateStr + 'T00:00:00');
    return Math.round((target - today) / 86400000);
}

/** 首页未完成卡片边框：逾期红、2天内黄、其余默认 */
function taskCardUrgencyClass(task) {
    if (task.status === 'COMPLETED') return '';
    if (task.timelinessStatus === 'OVERDUE') return 'overdue';
    const days = daysUntil(task.plannedCompletionDate);
    if (days !== null && days >= 0 && days <= 2) return 'warning';
    return '';
}

function taskUrgencyDisplay(task) {
    if (task.status === 'COMPLETED') {
        return { tagClass: timelinessClass(task.timelinessStatus), label: timelinessLabel(task.timelinessStatus) };
    }
    if (task.timelinessStatus === 'OVERDUE') {
        return { tagClass: 'overdue', label: '逾期' };
    }
    const days = daysUntil(task.plannedCompletionDate);
    if (days !== null && days >= 0 && days <= 2) {
        return { tagClass: 'warning', label: days === 0 ? '今日到期' : `${days}天内到期` };
    }
    return { tagClass: 'pending', label: timelinessLabel(task.timelinessStatus) };
}

function taskStatusLabel(status) {
    return {NOT_STARTED: '未开始', IN_PROGRESS: '进行中', COMPLETED: '已完成', STAGNANT: '停滞'}[status] || status;
}

function formatDate(d) {
    return d || '-';
}

function formatDateTime(iso) {
    if (!iso) return '-';
    const d = new Date(iso);
    return d.toLocaleString('zh-CN', { hour12: false });
}

function createCompleteButton(onClick) {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'complete-btn';
    btn.title = '标记完成';
    btn.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><polyline points="20 6 9 17 4 12"></polyline></svg>';
    btn.onclick = onClick;
    return btn;
}

function getProjectSortMeta(project, tasks) {
    const pts = tasks.filter(t => t.project.id === project.id);
    if (pts.length === 0) return { group: 2, key: project.name };
    const pending = pts.filter(t => t.status !== 'COMPLETED');
    if (pending.length === 0) return { group: 1, key: project.name };
    const hasOverdue = pending.some(t => t.timelinessStatus === 'OVERDUE');
    const dates = pending.map(t => t.plannedCompletionDate).filter(Boolean).sort();
    const nearest = dates[0] || '9999-12-31';
    return { group: 0, key: (hasOverdue ? '0_' : '1_') + nearest + '_' + project.name };
}

function sortProjectsForOverview(projects, tasks) {
    return [...projects].sort((a, b) => {
        const sa = getProjectSortMeta(a, tasks);
        const sb = getProjectSortMeta(b, tasks);
        if (sa.group !== sb.group) return sa.group - sb.group;
        return sa.key.localeCompare(sb.key, 'zh-CN');
    });
}

function sortTasksForOverview(tasks) {
    return [...tasks].sort((a, b) => {
        const aDone = a.status === 'COMPLETED';
        const bDone = b.status === 'COMPLETED';
        if (aDone !== bDone) return aDone ? 1 : -1;
        if (!aDone) {
            const aOver = a.timelinessStatus === 'OVERDUE';
            const bOver = b.timelinessStatus === 'OVERDUE';
            if (aOver !== bOver) return aOver ? -1 : 1;
            return String(a.plannedCompletionDate || '').localeCompare(String(b.plannedCompletionDate || ''));
        }
        return String(b.actualCompletionDate || '').localeCompare(String(a.actualCompletionDate || ''));
    });
}

function canManageTask(task, user) {
    if (!task?.assigner?.id || !user?.id) return false;
    if (user.role === 'ADMIN') return true;
    return Number(task.assigner.id) === Number(user.id);
}

function canRevertTask(task, user) {
    return task.status === 'COMPLETED' && canManageTask(task, user);
}

function canDeleteTask(task, user) {
    return canManageTask(task, user);
}

async function revertTask(taskId, onSuccess) {
    const reason = prompt('打回原因（可选）');
    if (reason === null) return;
    try {
        await api('/api/tasks/' + taskId + '/revert', {
            method: 'POST',
            body: JSON.stringify({ reason: reason || null })
        });
        if (onSuccess) await onSuccess();
    } catch (e) {
        showBriefToast('打回失败', e.message, true);
    }
}

async function deleteTask(taskId, onSuccess) {
    if (!confirm('确定删除该工作内容？此操作不可恢复。')) return;
    try {
        await api('/api/tasks/' + taskId, { method: 'DELETE' });
        if (onSuccess) await onSuccess();
    } catch (e) {
        showBriefToast('删除失败', e.message, true);
    }
}

function appendTaskActionButtons(container, task, user, onRefresh) {
    if (canRevertTask(task, user)) {
        const revertBtn = document.createElement('button');
        revertBtn.type = 'button';
        revertBtn.className = 'btn-text btn-revert';
        revertBtn.textContent = '打回';
        revertBtn.onclick = () => revertTask(task.id, onRefresh);
        container.appendChild(revertBtn);
    }
    if (canDeleteTask(task, user)) {
        const delBtn = document.createElement('button');
        delBtn.type = 'button';
        delBtn.className = 'btn-text btn-delete';
        delBtn.textContent = '删除';
        delBtn.onclick = () => deleteTask(task.id, onRefresh);
        container.appendChild(delBtn);
    }
}

async function setupDrainageCloudLink() {
    const sidebarEl = document.getElementById('drainageCloudNav');
    try {
        const res = await fetch('/api/public/drainage-cloud-link', { cache: 'no-store' });
        if (!res.ok) return;
        const data = await res.json();
        if (!data.configured || !data.url) {
            if (sidebarEl) sidebarEl.style.display = 'none';
            return;
        }
        if (sidebarEl) {
            sidebarEl.href = data.url;
            sidebarEl.style.display = 'block';
        }
    } catch (_) {}
}

async function initAppShell(user) {
    const nameEl = document.getElementById('userName');
    if (nameEl) nameEl.textContent = user.displayName;

    const logoutBtn = document.getElementById('logoutBtn');
    if (logoutBtn) {
        logoutBtn.onclick = async () => {
            await api('/api/auth/logout', {method: 'POST'});
            location.href = '/login';
        };
    }

    const adminNav = document.getElementById('adminNav');
    if (adminNav && user.role === 'ADMIN') {
        adminNav.style.display = 'block';
    }

    await setupDrainageCloudLink();
}

function groupTasksByType(tasks) {
    const map = new Map();
    tasks.forEach(t => {
        const type = t.project.projectTypeName || '未分类';
        if (!map.has(type)) map.set(type, []);
        map.get(type).push(t);
    });
    return map;
}

function renderTaskCard(task, { showComplete = false, onComplete } = {}) {
    const card = document.createElement('div');
    const urgency = taskCardUrgencyClass(task);
    const display = taskUrgencyDisplay(task);
    card.className = 'task-card' + (urgency ? ' ' + urgency : '');
    const metaParts = [
        `<span>资料：${task.materialType.name}</span>`,
        showComplete
            ? `<span>分配人：${task.assigner.displayName}</span>`
            : `<span>编制人：${task.assignee.displayName}</span>`,
        `<span>计划完成：${formatDate(task.plannedCompletionDate)}</span>`,
        `<span class="tag ${display.tagClass}">${display.label}</span>`
    ];
    if (showComplete) {
        metaParts.push(`<span>备注：${task.stagnationReason || '-'}</span>`);
        if (task.revertReason) {
            metaParts.push(`<span class="task-revert-note">打回备注：${task.revertReason}</span>`);
        }
    }
    card.innerHTML = `
        <div class="task-title">${task.project.name}</div>
        <div class="task-meta">${metaParts.join('')}</div>
    `;
    if (showComplete) {
        const actions = document.createElement('div');
        actions.className = 'task-actions';
        actions.appendChild(createCompleteButton(async () => {
            await api(`/api/tasks/${task.id}/complete`, {method: 'POST'});
            if (onComplete) await onComplete();
        }));
        card.appendChild(actions);
    }
    return card;
}

function renderGroupedTaskList(container, tasks, options = {}) {
    container.innerHTML = '';
    if (tasks.length === 0) {
        container.innerHTML = `<div class="empty">${options.emptyText || '暂无数据'}</div>`;
        return;
    }
    groupTasksByType(tasks).forEach((items, typeName) => {
        const group = document.createElement('div');
        group.className = 'type-group';
        group.innerHTML = `<h3 class="type-group-title">${typeName}</h3>`;
        const list = document.createElement('div');
        list.className = 'task-list';
        items.forEach(t => list.appendChild(renderTaskCard(t, options)));
        group.appendChild(list);
        container.appendChild(group);
    });
}

function showBriefToast(title, message, danger = false) {
    const container = document.getElementById('toastContainer');
    if (!container) return;
    container.innerHTML = '';
    const toast = document.createElement('div');
    toast.className = 'toast' + (danger ? ' danger' : '');
    toast.innerHTML = `<div class="toast-title">${title}</div><div class="toast-msg">${message}</div>`;
    container.appendChild(toast);
    setTimeout(() => { toast.remove(); }, 6000);
}

function showToasts(notifications) {
    const container = document.getElementById('toastContainer');
    if (!container) return;
    container.innerHTML = '';
    notifications.forEach(n => {
        const toast = document.createElement('div');
        toast.className = `toast ${n.title.includes('逾期') ? 'danger' : ''}`;
        toast.innerHTML = `<div class="toast-title">${n.title}</div><div class="toast-msg">${n.message}</div>`;
        container.appendChild(toast);
        setTimeout(() => api(`/api/notifications/${n.id}/read`, {method: 'POST'}).catch(() => {}), 8000);
    });
}

async function setupAssignDialog(user, onSuccess) {
    const dialog = document.getElementById('assignDialog');
    if (!dialog) return;

    const [types, materials, users] = await Promise.all([
        api('/api/project-types'),
        api('/api/material-types'),
        api('/api/users')
    ]);

    const typeSelect = document.getElementById('assignTypeSelect');
    const searchInput = document.getElementById('projectSearchInput');
    const searchResults = document.getElementById('projectSearchResults');
    const selectedProjectId = document.getElementById('selectedProjectId');
    const selectedProjectLabel = document.getElementById('selectedProjectLabel');
    const materialSelect = document.getElementById('materialSelect');
    const assigneeSelect = document.getElementById('assigneeSelect');

    typeSelect.innerHTML = '';
    types.forEach(t => {
        const opt = document.createElement('option');
        opt.value = t.id;
        opt.textContent = t.name;
        typeSelect.appendChild(opt);
    });

    materialSelect.innerHTML = '';
    materials.forEach(m => {
        const opt = document.createElement('option');
        opt.value = m.id;
        opt.textContent = m.name;
        materialSelect.appendChild(opt);
    });

    assigneeSelect.innerHTML = '';
    users.forEach(u => {
        const opt = document.createElement('option');
        opt.value = u.id;
        opt.textContent = u.displayName;
        if (u.id === user.id) opt.selected = true;
        assigneeSelect.appendChild(opt);
    });

    document.getElementById('plannedDate').valueAsDate = new Date(Date.now() + 86400000 * 3);

    function clearProjectSelection() {
        selectedProjectId.value = '';
        selectedProjectLabel.textContent = '';
        searchInput.value = '';
        searchResults.classList.remove('open');
        searchResults.innerHTML = '';
    }

    let searchTimer = null;
    async function doSearch(keyword) {
        const typeId = typeSelect.value;
        if (!typeId) return;
        searchResults.classList.add('open');
        searchResults.innerHTML = '<div class="search-result-empty">检索中...</div>';
        try {
            const projects = await api(
                '/api/projects/search?projectTypeId=' + typeId + '&keyword=' + encodeURIComponent(keyword || '')
            );
            searchResults.innerHTML = '';
            if (projects.length === 0) {
                searchResults.innerHTML = '<div class="search-result-empty">未找到匹配项目，请先点击右上角「导入新项目」同步文档，或换关键词试试</div>';
                return;
            }
            projects.forEach(p => {
                const item = document.createElement('div');
                item.className = 'search-result-item';
                item.textContent = p.name;
                item.onclick = () => {
                    selectedProjectId.value = p.id;
                    selectedProjectLabel.textContent = '已选：' + p.name;
                    searchInput.value = p.name;
                    searchResults.classList.remove('open');
                };
                searchResults.appendChild(item);
            });
        } catch (e) {
            searchResults.innerHTML = '<div class="search-result-empty">' + e.message + '</div>';
        }
    }

    searchInput.oninput = () => {
        clearTimeout(searchTimer);
        selectedProjectId.value = '';
        selectedProjectLabel.textContent = '';
        searchTimer = setTimeout(() => doSearch(searchInput.value.trim()), 350);
    };

    searchInput.onfocus = () => {
        if (searchInput.value.trim()) {
            doSearch(searchInput.value.trim());
        }
    };

    typeSelect.onchange = () => {
        clearProjectSelection();
    };

    document.addEventListener('click', (e) => {
        if (!e.target.closest('.project-search-wrap')) {
            searchResults.classList.remove('open');
        }
    });

    const assignBtn = document.getElementById('assignBtn');
    if (assignBtn) {
        assignBtn.onclick = () => {
            clearProjectSelection();
            dialog.showModal();
            searchInput.focus();
        };
    }

    document.getElementById('assignForm').onsubmit = async (e) => {
        e.preventDefault();
        if (!selectedProjectId.value) {
            alert('请先搜索并选择一个项目');
            return;
        }
        await api('/api/tasks/assign', {
            method: 'POST',
            body: JSON.stringify({
                projectId: Number(selectedProjectId.value),
                materialTypeId: Number(materialSelect.value),
                assigneeId: Number(assigneeSelect.value),
                plannedCompletionDate: document.getElementById('plannedDate').value,
                stagnationReason: document.getElementById('stagnationReason').value || null
            })
        });
        dialog.close();
        if (onSuccess) await onSuccess();
    };
}

async function renderOverviewForType(type, projects, tasks, user, onRefresh) {
    const container = document.getElementById('overviewTree');
    container.innerHTML = '';

    if (!type) {
        container.innerHTML = '<div class="overview-empty">暂无项目类型，请先在管理后台配置</div>';
        return;
    }

    const tasksByProjectId = new Map();
    tasks.forEach(t => {
        const pid = t.project.id;
        if (!tasksByProjectId.has(pid)) tasksByProjectId.set(pid, []);
        tasksByProjectId.get(pid).push(t);
    });

    const typeProjects = sortProjectsForOverview(
        projects.filter(p => p.projectTypeId === type.id),
        tasks
    );

    if (typeProjects.length === 0) {
        container.innerHTML = '<div class="overview-empty">该类型暂无项目，可通过「新增工作内容」搜索添加</div>';
        return;
    }

    typeProjects.forEach(project => {
        const projectTasks = sortTasksForOverview(tasksByProjectId.get(project.id) || []);
        const meta = getProjectSortMeta(project, tasks);
        const projectBlock = document.createElement('div');
        projectBlock.className = 'overview-project' + (meta.group === 2 ? ' overview-project-empty' : '');
        projectBlock.innerHTML = `<div class="overview-project-name">${project.name}</div>`;

        if (projectTasks.length === 0) {
            projectBlock.innerHTML += '<div class="overview-no-project">暂无工作安排</div>';
        } else {
            const table = document.createElement('table');
            table.className = 'progress-table';
            table.innerHTML = `
                <thead><tr>
                    <th>资料类型</th>
                    <th>负责人</th>
                    <th>计划完成</th>
                    <th>实际完成</th>
                    <th>状态</th>
                    <th>分配人</th>
                    <th>操作</th>
                </tr></thead>`;
            const tbody = document.createElement('tbody');

            projectTasks.forEach(t => {
                const tr = document.createElement('tr');
                const isDone = t.status === 'COMPLETED';
                const display = isDone
                    ? { tagClass: 'on-time', label: '已完成' }
                    : taskUrgencyDisplay(t);
                tr.innerHTML = `
                    <td>${t.materialType.name}</td>
                    <td>${t.assignee.displayName}</td>
                    <td>${formatDate(t.plannedCompletionDate)}</td>
                    <td>${formatDate(t.actualCompletionDate)}</td>
                    <td class="${isDone ? 'status-done' : 'status-pending'}">
                        ${isDone ? '已完成' : taskStatusLabel(t.status)}
                        ${!isDone ? `<span class="tag ${display.tagClass}">${display.label}</span>` : ''}
                    </td>
                    <td>${t.assigner.displayName}</td>
                    <td class="table-actions"></td>
                `;
                const actionCell = tr.querySelector('.table-actions');
                appendTaskActionButtons(actionCell, t, user, onRefresh);
                tbody.appendChild(tr);
            });

            table.appendChild(tbody);
            projectBlock.appendChild(table);
        }

        container.appendChild(projectBlock);
    });
}

function renderOverviewTypeTabs(types, selectedTypeId, onSelect) {
    const tabs = document.getElementById('overviewTypeTabs');
    if (!tabs) return;
    tabs.innerHTML = '';
    if (types.length === 0) {
        tabs.innerHTML = '<span class="hint">暂无项目类型，请先在管理后台配置</span>';
        return;
    }
    types.forEach(type => {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'type-tab' + (type.id === selectedTypeId ? ' active' : '');
        btn.textContent = type.name;
        btn.onclick = () => onSelect(type.id);
        tabs.appendChild(btn);
    });
}

async function refreshHome() {
    const [pending, completed, notifications] = await Promise.all([
        api('/api/dashboard/pending'),
        api('/api/dashboard/completed-today'),
        api('/api/notifications')
    ]);

    document.getElementById('pendingCount').textContent = pending.length;
    document.getElementById('completedCount').textContent = completed.length;

    renderGroupedTaskList(document.getElementById('pendingList'), pending, {
        showComplete: true,
        onComplete: refreshHome,
        emptyText: '暂无未完成工作 🎉'
    });

    renderGroupedTaskList(document.getElementById('completedList'), completed, {
        emptyText: '今日尚未完成任何任务'
    });

    showToasts(notifications);
}

async function initHomePage() {
    const user = await api('/api/auth/me');
    await initAppShell(user);
    await refreshHome();
    setInterval(refreshHome, 60000);
}

async function initOverviewPage() {
    const user = await api('/api/auth/me');
    await initAppShell(user);

    const overviewState = { types: [], projects: [], tasks: [], selectedTypeId: null };

    function refreshOverviewView() {
        const type = overviewState.types.find(t => t.id === overviewState.selectedTypeId);
        renderOverviewForType(type, overviewState.projects, overviewState.tasks, user, refreshOverview);
        renderOverviewTypeTabs(overviewState.types, overviewState.selectedTypeId, (id) => {
            overviewState.selectedTypeId = id;
            refreshOverviewView();
        });
    }

    async function refreshOverview() {
        const [types, projects, tasks] = await Promise.all([
            api('/api/project-types'),
            api('/api/projects'),
            api('/api/tasks/overview')
        ]);
        overviewState.types = types;
        overviewState.projects = projects;
        overviewState.tasks = tasks;
        if (!overviewState.selectedTypeId || !types.find(t => t.id === overviewState.selectedTypeId)) {
            overviewState.selectedTypeId = types.length ? types[0].id : null;
        }
        refreshOverviewView();
    }

    await setupAssignDialog(user, refreshOverview);
    await refreshOverview();

    const importBtn = document.getElementById('importProjectsBtn');
    if (importBtn) {
        importBtn.onclick = async () => {
            if (!overviewState.selectedTypeId) {
                showBriefToast('无法导入', '请先在下方选择项目类型', true);
                return;
            }
            const typeName = overviewState.types.find(t => t.id === overviewState.selectedTypeId)?.name || '';
            importBtn.disabled = true;
            const originalText = importBtn.textContent;
            importBtn.textContent = '导入中…';
            try {
                const result = await api('/api/project-types/' + overviewState.selectedTypeId + '/sync', {
                    method: 'POST'
                });
                let detail = result.message;
                if (result.addedNames && result.addedNames.length > 0) {
                    detail += '：' + result.addedNames.join('、');
                }
                showBriefToast(typeName + ' 导入完成', detail, false);
                await refreshOverview();
            } catch (e) {
                showBriefToast('导入失败', e.message, true);
            } finally {
                importBtn.disabled = false;
                importBtn.textContent = originalText;
            }
        };
    }

    const myWorkBtn = document.getElementById('myWorkBtn');
    if (myWorkBtn) {
        myWorkBtn.onclick = async () => {
            const assigned = await api('/api/tasks/my-assigned');
            renderMyWorkDialog(assigned, user, refreshOverview);
            document.getElementById('myWorkDialog').showModal();
        };
    }
}

function renderMyWorkDialog(tasks, user, onRefresh) {
    const summaryEl = document.getElementById('myWorkSummary');
    const listEl = document.getElementById('myWorkList');
    if (!summaryEl || !listEl) return;

    const pending = tasks.filter(t => t.status !== 'COMPLETED');
    const completed = tasks.filter(t => t.status === 'COMPLETED');
    const overdue = pending.filter(t => t.timelinessStatus === 'OVERDUE');

    summaryEl.innerHTML = `
        <div class="summary-cards">
            <div class="summary-card"><span class="summary-num">${tasks.length}</span><span class="summary-label">我派发的</span></div>
            <div class="summary-card warn"><span class="summary-num">${pending.length}</span><span class="summary-label">进行中</span></div>
            <div class="summary-card danger"><span class="summary-num">${overdue.length}</span><span class="summary-label">已逾期</span></div>
            <div class="summary-card ok"><span class="summary-num">${completed.length}</span><span class="summary-label">已完成</span></div>
        </div>`;

    listEl.innerHTML = '';
    if (tasks.length === 0) {
        listEl.innerHTML = '<div class="empty">您尚未派发任何工作内容</div>';
        return;
    }

    sortTasksForOverview(tasks).forEach(t => {
        const isDone = t.status === 'COMPLETED';
        const item = document.createElement('div');
        item.className = 'my-work-item' + (isDone ? ' done' : '');
        const display = isDone
            ? { tagClass: 'on-time', label: '已完成' }
            : taskUrgencyDisplay(t);
        item.innerHTML = `
            <div class="my-work-item-main">
                <strong>${t.project.name}</strong>
                <span class="hint">${t.project.projectTypeName || ''} · ${t.materialType.name}</span>
            </div>
            <div class="my-work-item-meta">
                <span>负责人：${t.assignee.displayName}</span>
                <span>计划：${formatDate(t.plannedCompletionDate)}</span>
                <span class="tag ${display.tagClass}">${display.label}</span>
            </div>
            <div class="my-work-item-actions"></div>`;
        const actions = item.querySelector('.my-work-item-actions');
        const refreshMyWork = async () => {
            const updated = await api('/api/tasks/my-assigned');
            renderMyWorkDialog(updated, user, onRefresh);
            if (onRefresh) await onRefresh();
        };
        appendTaskActionButtons(actions, t, user, refreshMyWork);
        listEl.appendChild(item);
    });
}

async function initAccountPage() {
    const user = await api('/api/auth/me');
    await initAppShell(user);

    document.getElementById('profileUsername').value = user.username;
    document.getElementById('profileDisplayName').value = user.displayName;

    document.getElementById('profileForm').onsubmit = async (e) => {
        e.preventDefault();
        const msg = document.getElementById('profileMsg');
        msg.textContent = '';
        msg.className = 'form-msg';
        try {
            const updated = await api('/api/account/profile', {
                method: 'PUT',
                body: JSON.stringify({
                    username: document.getElementById('profileUsername').value.trim(),
                    displayName: document.getElementById('profileDisplayName').value.trim(),
                    oldPassword: document.getElementById('profileOldPassword').value || null,
                    newPassword: document.getElementById('profileNewPassword').value || null
                })
            });
            msg.textContent = '保存成功';
            msg.className = 'form-msg success';
            document.getElementById('profileOldPassword').value = '';
            document.getElementById('profileNewPassword').value = '';
            const nameEl = document.getElementById('userName');
            if (nameEl) nameEl.textContent = updated.displayName;
        } catch (err) {
            msg.textContent = err.message;
            msg.className = 'form-msg error';
        }
    };
}

async function initAdminPage() {
    const user = await api('/api/auth/me');
    if (user.role !== 'ADMIN') {
        location.href = '/home';
        return;
    }
    document.getElementById('userName').textContent = user.displayName;
    document.getElementById('logoutBtn').onclick = async () => {
        await api('/api/auth/logout', {method: 'POST'});
        location.href = '/login';
    };

    const sectionTitles = {
        users: '账号管理',
        'project-types': '项目类型管理',
        materials: '资料类型管理',
        tencent: '腾讯文档配置',
        'drainage-cloud': '排水云链接',
        logs: '操作记录'
    };

    document.querySelectorAll('.admin-nav-item').forEach(btn => {
        btn.onclick = () => {
            const section = btn.dataset.adminSection;
            document.querySelectorAll('.admin-nav-item').forEach(b => b.classList.remove('active'));
            btn.classList.add('active');
            document.querySelectorAll('.admin-section').forEach(el => el.classList.add('hidden'));
            document.getElementById('adminSection-' + section).classList.remove('hidden');
            const titleEl = document.getElementById('adminPageTitle');
            if (titleEl) titleEl.textContent = sectionTitles[section] || '管理后台';
            if (section === 'logs') loadOperationLogs();
            if (section === 'tencent') loadTencentConfig();
            if (section === 'drainage-cloud') loadDrainageCloudConfig();
        };
    });

    async function loadDrainageCloudConfig() {
        const cfg = await api('/api/admin/drainage-cloud-link');
        document.getElementById('drainageCloudUrl').value = cfg.url || '';
    }

    document.getElementById('drainageCloudForm').onsubmit = async (e) => {
        e.preventDefault();
        const url = document.getElementById('drainageCloudUrl').value.trim();
        if (!url) {
            alert('请输入链接，或使用「清除链接」');
            return;
        }
        await api('/api/admin/drainage-cloud-link', {
            method: 'PUT',
            body: JSON.stringify({ url })
        });
        alert('排水云链接已保存');
    };

    document.getElementById('drainageCloudClearBtn').onclick = async () => {
        if (!confirm('确定清除排水云链接？清除后侧栏与登录页按钮将隐藏。')) return;
        await api('/api/admin/drainage-cloud-link', {
            method: 'PUT',
            body: JSON.stringify({ url: '' })
        });
        document.getElementById('drainageCloudUrl').value = '';
        alert('已清除');
    };

    async function loadTencentConfig() {
        const cfg = await api('/api/admin/tencent-docs-config');
        document.getElementById('cfgFileId').value = cfg.fileId || '';
        document.getElementById('cfgToken').value = '';
        const hint = document.getElementById('cfgTokenHint');
        hint.textContent = cfg.tokenConfigured
            ? '当前 Token 已配置：' + (cfg.token || '（来自配置文件）')
            : '尚未配置 Token，请填写后保存';
    }

    document.getElementById('tencentConfigForm').onsubmit = async (e) => {
        e.preventDefault();
        await api('/api/admin/tencent-docs-config', {
            method: 'PUT',
            body: JSON.stringify({
                token: document.getElementById('cfgToken').value,
                fileId: document.getElementById('cfgFileId').value.trim()
            })
        });
        document.getElementById('cfgToken').value = '';
        await loadTencentConfig();
        alert('配置已保存');
    };

    async function loadOperationLogs() {
        const list = document.getElementById('operationLogList');
        list.innerHTML = '<div class="hint">加载中...</div>';
        const logs = await api('/api/admin/operation-logs?limit=200');
        list.innerHTML = '';
        if (logs.length === 0) {
            list.innerHTML = '<div class="empty">暂无操作记录</div>';
            return;
        }
        logs.forEach(log => {
            const item = document.createElement('div');
            item.className = 'log-item';
            item.innerHTML = `
                <div class="log-item-head">
                    <span class="log-action">${log.actionLabel}</span>
                    <span class="log-time">${formatDateTime(log.createdAt)}</span>
                </div>
                <div class="log-detail">${log.operatorName} · ${log.detail || '-'}</div>`;
            list.appendChild(item);
        });
    }

    const ptForm = document.getElementById('projectTypeForm');
    const ptEditId = document.getElementById('ptEditId');
    const ptSubmitBtn = document.getElementById('ptSubmitBtn');
    const ptCancelBtn = document.getElementById('ptCancelBtn');

    function resetPtForm() {
        ptEditId.value = '';
        ptForm.reset();
        document.getElementById('ptColumn').value = 'H';
        document.getElementById('ptStartRow').value = '5';
        ptSubmitBtn.textContent = '添加类型';
        ptCancelBtn.style.display = 'none';
    }

    async function loadProjectTypes() {
        const list = document.getElementById('projectTypeList');
        list.innerHTML = '';
        const types = await api('/api/admin/project-types');
        types.filter(t => t.active).forEach(t => {
            const item = document.createElement('div');
            item.className = 'simple-item';
            item.innerHTML = `
                <div>
                    <strong>${t.name}</strong>
                    <div class="type-meta">子表: ${t.sheetId || '未配置'} · 列 ${t.nameColumn} 从第 ${t.startRow} 行 · ${t.active ? '启用' : '停用'}</div>
                </div>`;
            const actions = document.createElement('div');
            if (t.active) {
                const editBtn = document.createElement('button');
                editBtn.className = 'btn-text';
                editBtn.textContent = '编辑';
                editBtn.onclick = () => {
                    ptEditId.value = t.id;
                    document.getElementById('ptName').value = t.name;
                    document.getElementById('ptSheetId').value = t.sheetId || '';
                    document.getElementById('ptFileId').value = t.fileId || '';
                    document.getElementById('ptColumn').value = t.nameColumn || 'H';
                    document.getElementById('ptStartRow').value = t.startRow || 5;
                    ptSubmitBtn.textContent = '保存修改';
                    ptCancelBtn.style.display = 'inline-block';
                };
                const delBtn = document.createElement('button');
                delBtn.className = 'btn-text btn-delete';
                delBtn.textContent = '删除';
                delBtn.onclick = async () => {
                    if (!confirm('确定删除项目类型「' + t.name + '」？删除后不再显示。')) return;
                    await api('/api/admin/project-types/' + t.id, {method: 'DELETE'});
                    await loadProjectTypes();
                };
                actions.appendChild(editBtn);
                actions.appendChild(delBtn);
            }
            item.appendChild(actions);
            list.appendChild(item);
        });
    }

    ptForm.onsubmit = async (e) => {
        e.preventDefault();
        const body = {
            name: document.getElementById('ptName').value,
            sheetId: document.getElementById('ptSheetId').value,
            fileId: document.getElementById('ptFileId').value || null,
            nameColumn: document.getElementById('ptColumn').value || 'H',
            startRow: Number(document.getElementById('ptStartRow').value) || 5
        };
        if (ptEditId.value) {
            await api('/api/admin/project-types/' + ptEditId.value, {method: 'PUT', body: JSON.stringify(body)});
        } else {
            await api('/api/admin/project-types', {method: 'POST', body: JSON.stringify(body)});
        }
        resetPtForm();
        await loadProjectTypes();
    };

    ptCancelBtn.onclick = resetPtForm;

    async function loadMaterials() {
        const list = document.getElementById('materialList');
        list.innerHTML = '';
        const materials = await api('/api/admin/material-types');
        materials.forEach(m => {
            const item = document.createElement('div');
            item.className = 'simple-item';
            item.innerHTML = `<div><strong>${m.name}</strong><div class="hint">${m.description || ''}</div></div>`;
            const actions = document.createElement('div');
            actions.className = 'simple-item-actions';
            const btn = document.createElement('button');
            btn.className = 'btn-text btn-delete';
            btn.textContent = '删除';
            btn.onclick = async () => {
                if (!confirm('确定删除资料类型「' + m.name + '」？若已被工作任务使用将无法删除。')) return;
                try {
                    await api(`/api/material-types/${m.id}`, {method: 'DELETE'});
                    await loadMaterials();
                } catch (e) {
                    alert(e.message);
                }
            };
            actions.appendChild(btn);
            item.appendChild(actions);
            list.appendChild(item);
        });
    }

    document.getElementById('materialForm').onsubmit = async (e) => {
        e.preventDefault();
        await api('/api/material-types', {
            method: 'POST',
            body: JSON.stringify({
                name: document.getElementById('materialName').value,
                description: document.getElementById('materialDesc').value
            })
        });
        e.target.reset();
        await loadMaterials();
    };

    async function loadUsers() {
        const list = document.getElementById('userList');
        list.innerHTML = '';
        const users = await api('/api/admin/users');
        users.forEach(u => {
            const item = document.createElement('div');
            item.className = 'simple-item';
            const roleLabel = u.role === 'ADMIN' ? '管理员' : '普通用户';
            const statusLabel = u.active ? '启用' : '已停用';
            item.innerHTML = `
                <div>
                    <strong>${u.displayName}</strong>（${u.username}）
                    <div class="type-meta">${roleLabel} · ${statusLabel}</div>
                </div>`;
            const actions = document.createElement('div');
            actions.className = 'simple-item-actions';
            const isSelf = u.id === user.id;
            const resetPwdBtn = document.createElement('button');
            resetPwdBtn.className = 'btn-text';
            resetPwdBtn.textContent = '修改密码';
            resetPwdBtn.onclick = async () => {
                const newPassword = prompt('为「' + u.displayName + '」设置新密码（至少 6 位）');
                if (newPassword === null) return;
                if (newPassword.length < 6) {
                    alert('密码至少 6 位');
                    return;
                }
                try {
                    await api('/api/admin/users/' + u.id + '/password', {
                        method: 'PUT',
                        body: JSON.stringify({ newPassword })
                    });
                    alert('密码已更新');
                } catch (e) {
                    alert(e.message);
                }
            };
            actions.appendChild(resetPwdBtn);
            if (u.active && !isSelf) {
                const deactivateBtn = document.createElement('button');
                deactivateBtn.className = 'btn-text';
                deactivateBtn.textContent = '停用';
                deactivateBtn.onclick = async () => {
                    if (!confirm('确定停用账号「' + u.displayName + '」？停用后无法登录。')) return;
                    await api('/api/admin/users/' + u.id + '/deactivate', {method: 'POST'});
                    await loadUsers();
                };
                actions.appendChild(deactivateBtn);
            }
            if (!isSelf) {
                const deleteBtn = document.createElement('button');
                deleteBtn.className = 'btn-text btn-delete';
                deleteBtn.textContent = '删除';
                deleteBtn.onclick = async () => {
                    if (!confirm('永久删除账号「' + u.displayName + '」？此操作不可恢复。')) return;
                    try {
                        await api('/api/admin/users/' + u.id, {method: 'DELETE'});
                        await loadUsers();
                    } catch (e) {
                        alert(e.message);
                    }
                };
                actions.appendChild(deleteBtn);
            }
            item.appendChild(actions);
            list.appendChild(item);
        });
    }

    document.getElementById('userForm').onsubmit = async (e) => {
        e.preventDefault();
        await api('/api/admin/users', {
            method: 'POST',
            body: JSON.stringify({
                username: document.getElementById('newUsername').value.trim(),
                displayName: document.getElementById('newDisplayName').value.trim(),
                password: document.getElementById('newPassword').value,
                role: document.getElementById('newUserRole').value
            })
        });
        e.target.reset();
        document.getElementById('newUserRole').value = 'USER';
        await loadUsers();
    };

    await loadUsers();
    await loadProjectTypes();
    await loadMaterials();
    await loadTencentConfig();
}
