function pinFrozenColumns(root) {
    if (!root) {
        return;
    }
    var frozen = Number(root.getAttribute("data-frozen") || "0");
    var table = root.querySelector("table");
    if (!table || frozen <= 0) {
        return;
    }
    var headers = table.querySelectorAll("thead th");
    var offsets = [];
    var left = 0;
    for (var index = 0; index < headers.length; index++) {
        if (index < frozen) {
            offsets[index] = left;
            left += headers[index].getBoundingClientRect().width;
        }
    }
    var rows = table.querySelectorAll("tr");
    rows.forEach(function (row) {
        var cells = row.children;
        for (var cellIndex = 0; cellIndex < frozen && cellIndex < cells.length; cellIndex++) {
            cells[cellIndex].style.left = offsets[cellIndex] + "px";
        }
    });
}

function erpDataGrid(el) {
    return {
        goPage: el.getAttribute("data-page") || "1",
        init() {
            var root = el;
            var pin = function () {
                pinFrozenColumns(root);
            };
            pin();
            window.addEventListener("resize", pin);
            if (window.ResizeObserver) {
                var observer = new ResizeObserver(pin);
                observer.observe(root);
            }
        },
        setSize(event) {
            var url = new URL(window.location.href);
            url.searchParams.set("size", event.target.value);
            url.searchParams.set("page", "1");
            window.location.assign(url.toString());
        },
        go() {
            var max = parseInt(el.getAttribute("data-pages") || "1", 10);
            if (!max || max < 1) {
                max = 1;
            }
            var page = parseInt(this.goPage, 10);
            if (!page || page < 1) {
                page = 1;
            }
            if (page > max) {
                page = max;
            }
            var url = new URL(window.location.href);
            url.searchParams.set("page", String(page));
            window.location.assign(url.toString());
        },
        selectRow(event) {
            if (event.target.closest("a, button, summary")) {
                return;
            }
            var row = event.target.closest("tbody tr");
            if (!row || row.querySelector(".erp-data-grid__empty")) {
                return;
            }
            var selected = row.parentElement.querySelectorAll("tr.is-selected");
            selected.forEach(function (item) {
                if (item !== row) {
                    item.classList.remove("is-selected");
                }
            });
            row.classList.toggle("is-selected");
        }
    };
}

function erpGridDelete(button) {
    var id = button.getAttribute("data-delete-id");
    var name = button.getAttribute("data-delete-name") || "";
    var portal = document.getElementById("grid-actions-portal");
    var start = button;
    if (portal && portal.contains(button) && portal._triggerBtn) {
        start = portal._triggerBtn;
    }
    var node = start;
    while (node) {
        if (node._x_dataStack && node._x_dataStack.length) {
            var data = node._x_dataStack[0];
            if (typeof data.confirmDelete === "function") {
                if (typeof closeGridActionsMenu === "function") {
                    closeGridActionsMenu(false);
                }
                data.confirmDelete(id, name);
                return;
            }
            if (typeof data.confirmDeleteProject === "function") {
                if (typeof closeGridActionsMenu === "function") {
                    closeGridActionsMenu(false);
                }
                data.confirmDeleteProject(id, name);
                return;
            }
        }
        node = node.parentElement;
    }
}

function erpSubmitSearch(event) {
    if (event) {
        event.preventDefault();
    }
    var form = event ? event.target : null;
    var input = form ? form.querySelector("input[type='search'], input[name='search']") : null;
    var url = new URL(window.location.href);
    url.searchParams.set("search", input ? input.value : "");
    url.searchParams.set("page", "1");
    window.location.assign(url.toString());
    return false;
}

window.pinFrozenColumns = pinFrozenColumns;
window.erpDataGrid = erpDataGrid;
window.erpGridDelete = erpGridDelete;
window.erpSubmitSearch = erpSubmitSearch;

var activeGridColumnFilter = null;
var GRID_FILTER_GAP = 4;
var GRID_FILTER_MARGIN = 8;

function positionGridColumnFilterPanel(triggerRect, menuSize, viewport) {
    var placer = window.positionGridActionsMenu;
    if (typeof placer === "function") {
        return placer(triggerRect, menuSize, viewport);
    }
    var left = triggerRect.left;
    var top = triggerRect.bottom + GRID_FILTER_GAP;
    if (top + menuSize.height > viewport.height - GRID_FILTER_MARGIN) {
        var flipped = triggerRect.top - menuSize.height - GRID_FILTER_GAP;
        if (flipped >= GRID_FILTER_MARGIN) {
            top = flipped;
        } else {
            top = Math.max(GRID_FILTER_MARGIN, viewport.height - menuSize.height - GRID_FILTER_MARGIN);
        }
    }
    if (left + menuSize.width > viewport.width - GRID_FILTER_MARGIN) {
        left = viewport.width - menuSize.width - GRID_FILTER_MARGIN;
    }
    if (left < GRID_FILTER_MARGIN) {
        left = GRID_FILTER_MARGIN;
    }
    if (top < GRID_FILTER_MARGIN) {
        top = GRID_FILTER_MARGIN;
    }
    return {left: left, top: top};
}

function placeOpenGridColumnFilter() {
    if (!activeGridColumnFilter) {
        return;
    }
    var button = activeGridColumnFilter.button;
    var panel = activeGridColumnFilter.panel;
    if (!button.isConnected || !panel.isConnected) {
        closeGridColumnFilter(false);
        return;
    }
    var rect = button.getBoundingClientRect();
    if (rect.bottom < 0 || rect.top > window.innerHeight
            || rect.right < 0 || rect.left > window.innerWidth) {
        closeGridColumnFilter(false);
        return;
    }
    var placed = positionGridColumnFilterPanel(
        rect,
        {width: panel.offsetWidth, height: panel.offsetHeight},
        {width: window.innerWidth, height: window.innerHeight}
    );
    panel.style.position = "fixed";
    panel.style.right = "auto";
    panel.style.left = placed.left + "px";
    panel.style.top = placed.top + "px";
    panel.style.zIndex = "9999";
}

function onGridColumnFilterReposition() {
    placeOpenGridColumnFilter();
}

function bindGridColumnFilterListeners() {
    document.addEventListener("mousedown", onGridColumnFilterPointer, true);
    document.addEventListener("keydown", onGridColumnFilterKey, true);
    document.addEventListener("scroll", onGridColumnFilterReposition, true);
    window.addEventListener("resize", onGridColumnFilterReposition);
}

function unbindGridColumnFilterListeners() {
    document.removeEventListener("mousedown", onGridColumnFilterPointer, true);
    document.removeEventListener("keydown", onGridColumnFilterKey, true);
    document.removeEventListener("scroll", onGridColumnFilterReposition, true);
    window.removeEventListener("resize", onGridColumnFilterReposition);
}

function closeGridColumnFilter(restoreFocus) {
    if (!activeGridColumnFilter) {
        return;
    }
    var panel = activeGridColumnFilter.panel;
    var button = activeGridColumnFilter.button;
    unbindGridColumnFilterListeners();
    if (panel && panel.parentNode) {
        panel.parentNode.removeChild(panel);
    }
    if (button) {
        button.setAttribute("aria-expanded", "false");
        if (restoreFocus !== false) {
            button.focus();
        }
    }
    activeGridColumnFilter = null;
}

function onGridColumnFilterPointer(event) {
    if (!activeGridColumnFilter) {
        return;
    }
    if (activeGridColumnFilter.panel.contains(event.target)
            || activeGridColumnFilter.button.contains(event.target)) {
        return;
    }
    closeGridColumnFilter();
}

function onGridColumnFilterKey(event) {
    if (!activeGridColumnFilter) {
        return;
    }
    if (event.key === "Escape") {
        event.preventDefault();
        closeGridColumnFilter();
        return;
    }
    var options = activeGridColumnFilter.panel.querySelectorAll("[role='option']");
    if (!options.length || (event.key !== "ArrowDown" && event.key !== "ArrowUp" && event.key !== "Enter")) {
        return;
    }
    var current = activeGridColumnFilter.panel.querySelector("[role='option'][aria-selected='true']");
    var index = current ? Array.prototype.indexOf.call(options, current) : -1;
    if (event.key === "Enter" && current) {
        event.preventDefault();
        current.click();
        return;
    }
    if (event.key === "ArrowDown") {
        event.preventDefault();
        index = Math.min(options.length - 1, index + 1);
    } else if (event.key === "ArrowUp") {
        event.preventDefault();
        index = Math.max(0, index - 1);
    }
    options.forEach(function (option) { option.setAttribute("aria-selected", "false"); });
    options[index].setAttribute("aria-selected", "true");
    options[index].focus();
}

function parseFilterValues(raw) {
    if (!raw) {
        return [];
    }
    try {
        var parsed = JSON.parse(raw);
        return Array.isArray(parsed) ? parsed : [];
    } catch (error) {
        return [];
    }
}

function formatGridCount(value) {
    var number = Number(value);
    if (!isFinite(number)) {
        return "";
    }
    return new Intl.NumberFormat("tr-TR", { maximumFractionDigits: 0 }).format(number);
}

function activeFilterMode(panel) {
    var active = panel.querySelector("[data-filter-mode].is-active");
    if (active) {
        return active.getAttribute("data-filter-mode") || "contains";
    }
    var hidden = panel.querySelector("input[name^='co.']");
    return hidden ? hidden.value : "contains";
}

function setActiveFilterMode(panel, mode) {
    var buttons = panel.querySelectorAll("[data-filter-mode]");
    buttons.forEach(function (button) {
        var selected = button.getAttribute("data-filter-mode") === mode;
        button.classList.toggle("is-active", selected);
        button.setAttribute("aria-pressed", selected ? "true" : "false");
    });
    var kind = panel.getAttribute("data-filter-kind") || "text";
    if (kind !== "text") {
        var hidden = panel.querySelector("input[name^='co.']");
        if (hidden) {
            hidden.value = mode;
        }
        var toField = panel.querySelector(".erp-data-grid__colfilter-to");
        if (toField) {
            toField.classList.toggle("is-hidden", mode !== "between");
        }
    }
    applyOptionSearch(panel);
    placeOpenGridColumnFilter();
}

function optionMatches(label, query, mode) {
    var left = String(label || "").toLocaleLowerCase("tr");
    var right = String(query || "").trim().toLocaleLowerCase("tr");
    if (!right) {
        return true;
    }
    if (mode === "equals") {
        return left === right;
    }
    if (mode === "starts") {
        return left.indexOf(right) === 0;
    }
    if (mode === "not_contains") {
        return left.indexOf(right) < 0;
    }
    return left.indexOf(right) >= 0;
}

function visibleFilterOptions(panel) {
    return Array.prototype.filter.call(
        panel.querySelectorAll(".erp-data-grid__colfilter-option"),
        function (row) { return !row.hidden; }
    );
}

function refreshFilterSelection(panel) {
    var visible = visibleFilterOptions(panel);
    var visibleChecked = visible.filter(function (row) {
        var box = row.querySelector("input");
        return box && box.checked;
    }).length;
    var selectAll = panel.querySelector("[data-select-all]");
    if (selectAll) {
        selectAll.checked = visible.length > 0 && visibleChecked === visible.length;
        selectAll.indeterminate = visibleChecked > 0 && visibleChecked < visible.length;
    }
    var countLabel = panel.querySelector("[data-option-count]");
    if (countLabel) {
        countLabel.textContent = "(" + formatGridCount(visible.length) + ")";
    }
    var status = panel.querySelector("[data-filter-status]");
    var totalChecked = panel.querySelectorAll(".erp-data-grid__colfilter-option input:checked").length;
    if (status) {
        status.textContent = formatGridCount(totalChecked) + " seçenek aktif";
    }
}

function applyOptionSearch(panel) {
    var search = panel.querySelector("[data-filter-search]");
    var query = search ? search.value : "";
    var mode = activeFilterMode(panel);
    panel.querySelectorAll(".erp-data-grid__colfilter-option").forEach(function (row) {
        row.hidden = !optionMatches(row.getAttribute("data-label"), query, mode);
    });
    refreshFilterSelection(panel);
}

function fillGridColumnFilterValues(list, values, selected) {
    var panel = list.closest("form") || list.parentElement;
    list.innerHTML = "";
    if (!values || !values.length) {
        var empty = document.createElement("div");
        empty.className = "erp-data-grid__colfilter-empty";
        empty.textContent = "Değer yok";
        list.appendChild(empty);
        refreshFilterSelection(panel);
        placeOpenGridColumnFilter();
        return;
    }
    var chosen = selected || [];
    values.forEach(function (item) {
        var label = item.label || item.value || "";
        var row = document.createElement("label");
        row.className = "erp-data-grid__colfilter-option";
        row.setAttribute("data-label", label);
        var box = document.createElement("input");
        box.type = "checkbox";
        box.value = item.value;
        box.checked = chosen.indexOf(item.value) >= 0;
        if (box.checked) {
            row.classList.add("is-checked");
        }
        box.addEventListener("change", function () {
            row.classList.toggle("is-checked", box.checked);
            refreshFilterSelection(panel);
        });
        var text = document.createElement("span");
        text.className = "erp-data-grid__colfilter-option-label";
        text.textContent = label;
        var count = document.createElement("span");
        count.className = "erp-data-grid__colfilter-option-count";
        if (item.count) {
            count.textContent = formatGridCount(item.count);
        }
        row.appendChild(box);
        row.appendChild(text);
        row.appendChild(count);
        list.appendChild(row);
    });
    applyOptionSearch(panel);
    placeOpenGridColumnFilter();
}

function loadGridColumnFilterValues(url, list, selected) {
    list.textContent = "Yükleniyor…";
    fetch(url, { credentials: "same-origin", headers: { "Accept": "application/json" } })
        .then(function (response) { return response.ok ? response.json() : []; })
        .then(function (values) { fillGridColumnFilterValues(list, values, selected); })
        .catch(function () { fillGridColumnFilterValues(list, [], selected); });
}

function bindGridColumnFilterPanel(panel, button) {
    var closeButton = panel.querySelector(".erp-data-grid__colfilter-close");
    if (closeButton) {
        closeButton.addEventListener("click", function (event) {
            event.preventDefault();
            closeGridColumnFilter();
        });
    }
    panel.querySelectorAll("[data-filter-mode]").forEach(function (modeButton) {
        modeButton.addEventListener("click", function () {
            setActiveFilterMode(panel, modeButton.getAttribute("data-filter-mode"));
        });
    });
    var search = panel.querySelector("[data-filter-search]");
    if (search) {
        search.addEventListener("input", function () {
            applyOptionSearch(panel);
        });
    }
    var selectAll = panel.querySelector("[data-select-all]");
    if (selectAll) {
        selectAll.addEventListener("change", function () {
            visibleFilterOptions(panel).forEach(function (row) {
                var box = row.querySelector("input");
                if (box) {
                    box.checked = selectAll.checked;
                    row.classList.toggle("is-checked", box.checked);
                }
            });
            refreshFilterSelection(panel);
        });
    }
    var clearSelection = panel.querySelector("[data-clear-selection]");
    if (clearSelection) {
        clearSelection.addEventListener("click", function () {
            panel.querySelectorAll(".erp-data-grid__colfilter-option input").forEach(function (box) {
                box.checked = false;
                if (box.parentElement) {
                    box.parentElement.classList.remove("is-checked");
                }
            });
            refreshFilterSelection(panel);
        });
    }
    var kind = button.getAttribute("data-filter-kind") || "text";
    if (kind !== "text") {
        setActiveFilterMode(panel, activeFilterMode(panel));
        return;
    }
    var operator = button.getAttribute("data-filter-operator") || "contains";
    var selected = parseFilterValues(button.getAttribute("data-filter-values"));
    if (operator !== "one_of" && operator !== "equals" && search && selected.length) {
        search.value = selected[0];
    }
    panel.addEventListener("submit", function (event) {
        var checked = panel.querySelectorAll(".erp-data-grid__colfilter-option input:checked");
        var valueName = panel.getAttribute("data-value-name");
        var operatorInput = panel.querySelector("input[name^='co.']");
        if (checked.length > 0) {
            if (operatorInput) {
                operatorInput.value = checked.length > 1 ? "one_of" : "equals";
            }
            Array.prototype.forEach.call(checked, function (box) {
                box.name = valueName;
            });
            return;
        }
        var typed = search ? search.value.trim() : "";
        if (!typed) {
            event.preventDefault();
            var status = panel.querySelector("[data-filter-status]");
            if (status) {
                status.textContent = "Bir seçenek işaretleyin veya arama yazın";
            }
            return;
        }
        if (operatorInput) {
            operatorInput.value = activeFilterMode(panel);
        }
        var hidden = document.createElement("input");
        hidden.type = "hidden";
        hidden.name = valueName;
        hidden.value = typed;
        panel.appendChild(hidden);
    });
}

function syncGridColumnFilterRange(select) {
    if (!select) {
        return;
    }
    var form = select.form || select.closest("form");
    if (!form) {
        return;
    }
    var toField = form.querySelector(".erp-data-grid__colfilter-to");
    if (!toField) {
        return;
    }
    if (select.value === "between") {
        toField.classList.remove("is-hidden");
    } else {
        toField.classList.add("is-hidden");
    }
    if (typeof placeOpenGridColumnFilter === "function") {
        placeOpenGridColumnFilter();
    }
}

function toggleGridColumnFilter(event, button) {
    event.preventDefault();
    event.stopPropagation();
    if (activeGridColumnFilter && activeGridColumnFilter.button === button) {
        closeGridColumnFilter();
        return;
    }
    closeGridColumnFilter(false);
    var template = button.parentElement.querySelector(".erp-data-grid__colfilter-tpl");
    if (!template) {
        return;
    }
    var panel = template.content.firstElementChild.cloneNode(true);
    panel.classList.add("erp-data-grid__colfilter-panel");
    panel.style.cssText = "position:fixed;visibility:hidden;left:0;top:0;right:auto;z-index:9999;";
    document.body.appendChild(panel);
    button.setAttribute("aria-expanded", "true");
    activeGridColumnFilter = { button: button, panel: panel };
    placeOpenGridColumnFilter();
    panel.style.visibility = "visible";
    var kind = button.getAttribute("data-filter-kind") || "text";
    var list = panel.querySelector(".erp-data-grid__colfilter-values");
    var selected = parseFilterValues(button.getAttribute("data-filter-values"));
    bindGridColumnFilterPanel(panel, button);
    if (list && kind === "text" && button.getAttribute("data-values-url")) {
        var chosen = button.getAttribute("data-filter-operator") === "contains"
                || button.getAttribute("data-filter-operator") === "starts"
                || button.getAttribute("data-filter-operator") === "not_contains"
            ? []
            : selected;
        loadGridColumnFilterValues(button.getAttribute("data-values-url"), list, chosen);
    }
    var search = panel.querySelector("[data-filter-search]");
    var input = panel.querySelector("input[name^='cf.']");
    var focusTarget = search || input;
    if (focusTarget) {
        focusTarget.focus();
        if (focusTarget !== search && typeof focusTarget.select === "function") {
            focusTarget.select();
        }
    }
    bindGridColumnFilterListeners();
    if (window.lucide) {
        window.lucide.createIcons();
    }
}

window.positionGridColumnFilterPanel = positionGridColumnFilterPanel;
window.placeOpenGridColumnFilter = placeOpenGridColumnFilter;
window.syncGridColumnFilterRange = syncGridColumnFilterRange;
window.toggleGridColumnFilter = toggleGridColumnFilter;
window.closeGridColumnFilter = closeGridColumnFilter;
