// Tabulator 6 Data Grid for Admin User Management
let usersTable;

function initUsersGrid() {
    const tableElement = document.getElementById("users-table");
    if (!tableElement) return;

    usersTable = new Tabulator("#users-table", {
        ...erpGridDefaults(),
        pagination: true,
        paginationMode: "remote",
        paginationSize: window.ERP_GRID_PAGE_SIZE || 25,
        paginationSizeSelector: [5, 10, 25, 50],
        ajaxURL: "/admin/users/api/data",
        ajaxConfig: {
            method: "GET",
            headers: {
                "Accept": "application/json",
            },
        },
        ajaxURLGenerator: function (url, config, params) {
            return erpGridAjaxUrl(url, params, "search-input", function () {
                const filters = currentUserFilters();
                let extra = "";
                (filters.roles || []).forEach(function (role) {
                    extra += `&roles=${encodeURIComponent(role)}`;
                });
                if (filters.enabled !== "") {
                    extra += `&enabled=${encodeURIComponent(filters.enabled)}`;
                }
                return extra;
            });
        },
        ajaxResponse: function (url, params, response) {
            return erpGridAjaxResponse("users-table", response);
        },
        placeholder: "Kullanıcı kaydı bulunamadı.",
        columns: turkishExportColumns([
            erpResponsiveCollapseColumn(),
            erpIndexColumn(),
            {title: "ID", field: "id", width: 70, sorter: "number"},
            {
                title: "Kullanıcı",
                field: "username",
                responsive: 0,
                formatter: function (cell) {
                    const row = cell.getRow().getData();
                    return `<div>
                        <a href="/admin/users/${row.id}" class="font-semibold text-slate-800 hover:text-amber-700 underline">${gridText(row.fullName || row.username)}</a>
                        <div class="text-xs text-slate-500">@${gridText(row.username)}</div>
                    </div>`;
                }
            },
            {title: "E-Posta", field: "email", minWidth: 200},
            {
                title: "Roller",
                field: "roles",
                formatter: function (cell) {
                    const roles = cell.getValue();
                    if (!roles || roles.length === 0) return `<span class="text-xs text-slate-400">Rol Yok</span>`;
                    return roles.map(r => {
                        const label = userRoleLabel(r);
                        const isAdm = r === "ROLE_ADMIN" || r === "ADMIN";
                        return `<span class="inline-flex items-center px-2 py-0.5 rounded text-xs font-medium ${isAdm ? 'bg-amber-100 text-amber-800' : 'bg-blue-100 text-blue-800'} mr-1">${label}</span>`;
                    }).join("");
                }
            },
            {
                title: "Durum",
                field: "enabled",
                width: 110,
                formatter: function (cell) {
                    const enabled = cell.getValue();
                    const id = cell.getRow().getData().id;
                    return `<button onclick="toggleUserStatus(${id})" class="px-2.5 py-1 text-xs font-medium rounded-full cursor-pointer transition ${enabled ? 'bg-emerald-100 text-emerald-800 hover:bg-emerald-200' : 'bg-rose-100 text-rose-800 hover:bg-rose-200'}">
                        ${enabled ? '● Aktif' : '○ Askıda'}
                    </button>`;
                }
            },
            {
                title: "Kayıt Tarihi",
                field: "createdAt",
                width: 140,
                formatter: function (cell) {
                    const val = cell.getValue();
                    if (!val) return "-";
                    return new Date(val).toLocaleDateString('tr-TR');
                }
            },
            {
                title: "İşlemler",
                width: 130,
                headerSort: false,
                responsive: 0,
                formatter: function (cell) {
                    const row = cell.getRow().getData();
                    const id = row.id;
                    const label = gridText(row.fullName || row.username);
                    const safeLabel = String(label).replace(/\\/g, "\\\\").replace(/'/g, "\\'");
                    return gridActionsHtml([
                        {icon: 'eye', label: 'Detay', href: '/admin/users/' + id},
                        {icon: 'edit-3', label: 'Düzenle', href: '/admin/users/' + id + '/edit'},
                        {icon: 'key', label: 'Şifre Sıfırla', href: '/admin/users/' + id + '/reset-password'},
                        {divider: true},
                        {icon: 'trash-2', label: 'Sil', onclick: "openDeleteUser(" + id + ", '" + safeLabel + "')", danger: true}
                    ]);
                }
            }
        ])
    });

    attachTabulatorPagingAnimation(usersTable);
    bindGridSearch(usersTable, "search-input");
    usersTable.on("renderComplete", function () {
        if (window.lucide) window.lucide.createIcons();
        if (window.htmx && usersTable.element) {
            window.htmx.process(usersTable.element);
        }
    });
}

function userRoleLabel(roleName) {
    const labels = window.USER_ROLE_LABELS || {};
    if (roleName && labels[roleName]) {
        return labels[roleName];
    }
    return roleName ? String(roleName).replace("ROLE_", "") : "";
}

function selectedRoleFiltersFromDom() {
    return Array.from(document.querySelectorAll("[data-role-filter]:checked"))
        .map(el => el.value)
        .filter(Boolean);
}

function currentUserFilters() {
    const root = document.querySelector("[data-users-filters]");
    if (root && window.Alpine && typeof Alpine.$data === "function") {
        const data = Alpine.$data(root);
        return {
            roles: Array.isArray(data.selectedRoles) ? data.selectedRoles.slice() : [],
            enabled: data.enabled === undefined || data.enabled === null ? "" : String(data.enabled)
        };
    }
    return {
        roles: selectedRoleFiltersFromDom(),
        enabled: document.getElementById("filter-enabled")?.value || ""
    };
}

function onRoleFilterChange(roleName, isChecked) {
    const root = document.querySelector("[data-users-filters]");
    if (root && window.Alpine && typeof Alpine.$data === "function") {
        const data = Alpine.$data(root);
        const selected = Array.isArray(data.selectedRoles) ? data.selectedRoles : [];
        const index = selected.indexOf(roleName);
        if (isChecked && index < 0) {
            selected.push(roleName);
        } else if (!isChecked && index >= 0) {
            selected.splice(index, 1);
        }
        data.selectedRoles = selected;
    }
    reloadUsersGrid();
}

function reloadUsersGrid() {
    if (usersTable) {
        usersTable.replaceData();
    }
}

function toggleUserStatus(id) {
    const csrfToken = document.querySelector('meta[name="_csrf"]')?.getAttribute('content');
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.getAttribute('content');

    const headers = {};
    if (csrfHeader && csrfToken) headers[csrfHeader] = csrfToken;

    fetch(`/admin/users/${id}/toggle-status`, {
        method: 'POST',
        headers: headers
    }).then(res => {
        if (res.ok) reloadUsersGrid();
    });
}

let pendingDeleteUserId = null;

function openDeleteUser(id, displayName) {
    pendingDeleteUserId = id;
    const dialog = document.getElementById("delete-user-dialog");
    const nameEl = document.getElementById("delete-user-name");
    if (nameEl) {
        nameEl.textContent = displayName || ("#" + id);
    }
    if (dialog && typeof dialog.showModal === "function") {
        dialog.showModal();
        return;
    }
    window.erpConfirm({
        title: "Kullanıcıyı Sil",
        name: displayName || ("#" + id),
        detail: "kullanıcısını arşivlemek istediğinize emin misiniz?",
        confirmLabel: "Evet, Sil"
    }).then(function (accepted) {
        if (accepted) {
            confirmDeleteUser();
        }
    });
}

function confirmDeleteUser() {
    if (!pendingDeleteUserId) {
        return;
    }
    const dialog = document.getElementById("delete-user-dialog");
    const csrfToken = document.querySelector('meta[name="_csrf"]')?.getAttribute('content');
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.getAttribute('content');
    const headers = {};
    if (csrfHeader && csrfToken) {
        headers[csrfHeader] = csrfToken;
    }

    fetch(`/admin/users/${pendingDeleteUserId}/delete`, {
        method: 'POST',
        headers: headers
    }).then(res => {
        if (res.ok) {
            if (dialog) {
                dialog.close();
            }
            pendingDeleteUserId = null;
            reloadUsersGrid();
        }
    });
}

document.addEventListener("DOMContentLoaded", function () {
    initUsersGrid();
    const confirmBtn = document.getElementById("confirm-delete-user");
    if (confirmBtn) {
        confirmBtn.addEventListener("click", confirmDeleteUser);
    }
    document.querySelectorAll("#delete-user-dialog button[value='cancel']").forEach(function (btn) {
        btn.addEventListener("click", function () {
            btn.closest("dialog")?.close();
            pendingDeleteUserId = null;
        });
    });
});

window.initUsersGrid = initUsersGrid;
window.reloadUsersGrid = reloadUsersGrid;
window.toggleUserStatus = toggleUserStatus;
window.openDeleteUser = openDeleteUser;
window.confirmDeleteUser = confirmDeleteUser;
