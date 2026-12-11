// Notes editor. TipTap writes HTML into the hidden field; plain text still loads.
function isNotesFieldName(name) {
    return name === "notes" || name === "saleNotes" || /Notes$/.test(name || "");
}

function isRichTextFieldName(name) {
    if (isNotesFieldName(name)) {
        return true;
    }
    return name === "description" || /Description$/.test(name || "");
}

function writeEditorHtml(hidden, html) {
    hidden.dataset.editorSyncing = "1";
    hidden.value = emptyEditorHtml(html);
    hidden.dispatchEvent(new Event("input", {bubbles: true}));
    delete hidden.dataset.editorSyncing;
}

function emptyEditorHtml(html) {
    const value = html || "";
    if (value === "<p></p>" || value === "<p><br></p>") {
        return "";
    }
    return value;
}

function mountPlainNotes(holder, hidden) {
    holder.setAttribute("contenteditable", "true");
    holder.className = "erp-notes-editor__body";
    holder.innerHTML = hidden.value || "";
    const write = function () {
        writeEditorHtml(hidden, holder.innerHTML);
    };
    holder.addEventListener("input", write);
    return write;
}

function mountTipTapNotes(holder, hidden) {
    const api = window.ErpTipTap;
    if (!api || typeof api.Editor !== "function" || !api.StarterKit) {
        return null;
    }
    const editor = new api.Editor({
        element: holder,
        extensions: [api.StarterKit],
        content: hidden.value || "",
        editorProps: {
            attributes: {
                class: "erp-notes-editor__body"
            }
        },
        onUpdate: function (update) {
            writeEditorHtml(hidden, update.editor.getHTML());
        }
    });
    holder.querySelector(".ProseMirror");
    return editor;
}

function bindEditorToolbar(toolbar, editor) {
    toolbar.querySelectorAll("[data-editor-command]").forEach(function (button) {
        button.addEventListener("click", function (event) {
            event.preventDefault();
            const command = button.getAttribute("data-editor-command");
            const chain = editor.chain().focus();
            if (command === "bold") {
                chain.toggleBold().run();
            } else if (command === "italic") {
                chain.toggleItalic().run();
            } else if (command === "bullet") {
                chain.toggleBulletList().run();
            } else if (command === "ordered") {
                chain.toggleOrderedList().run();
            }
        });
    });
}

function initDualEditor(containerId, hiddenInputId, options) {
    const container = typeof containerId === "string" ? document.getElementById(containerId) : containerId;
    const hiddenInput = typeof hiddenInputId === "string" ? document.getElementById(hiddenInputId) : hiddenInputId;
    if (!container || !hiddenInput || container.dataset.editorReady === "1") {
        return;
    }
    const compact = !!(options && options.compact);
    container.dataset.editorReady = "1";
    makeHostFullWidth(container);
    container.innerHTML = ""
        + "<div class=\"erp-notes-editor" + (compact ? " is-compact" : "") + "\">"
        + "<div class=\"erp-notes-editor__bar\" role=\"toolbar\" aria-label=\"Not biçimi\">"
        + "<button type=\"button\" data-editor-command=\"bold\" aria-label=\"Kalın\"><strong>B</strong></button>"
        + "<button type=\"button\" data-editor-command=\"italic\" aria-label=\"İtalik\"><em>I</em></button>"
        + "<button type=\"button\" data-editor-command=\"bullet\" aria-label=\"Madde listesi\">• Liste</button>"
        + "<button type=\"button\" data-editor-command=\"ordered\" aria-label=\"Numaralı liste\">1. Liste</button>"
        + "</div>"
        + "<div data-editor-mount></div>"
        + "</div>";
    const holder = container.querySelector("[data-editor-mount]");
    const editor = mountTipTapNotes(holder, hiddenInput);
    let writePlain = null;
    if (!editor) {
        writePlain = mountPlainNotes(holder, hiddenInput);
    } else {
        bindEditorToolbar(container, editor);
    }
    hiddenInput.addEventListener("input", function () {
        if (hiddenInput.dataset.editorSyncing === "1") {
            return;
        }
        const next = hiddenInput.value || "";
        if (editor) {
            editor.commands.setContent(next, {emitUpdate: false});
            return;
        }
        holder.innerHTML = next;
    });
    const form = hiddenInput.form;
    if (form) {
        form.addEventListener("submit", function () {
            if (editor) {
                writeEditorHtml(hiddenInput, editor.getHTML());
            } else if (writePlain) {
                writePlain();
            }
        });
    }
}

function uniqueEditorId(base) {
    let id = base;
    let n = 1;
    while (document.getElementById(id)) {
        id = base + "-" + (++n);
    }
    return id;
}

function makeHostFullWidth(container) {
    if (!container) {
        return;
    }
    container.classList.add("col-span-full", "w-full");
    container.style.gridColumn = "1 / -1";
    container.style.width = "100%";
    let el = container.parentElement;
    while (el && el !== document.body && !el.classList.contains("erp-form-card")
            && !el.classList.contains("erp-form-body") && el.tagName.toLowerCase() !== "form") {
        const parent = el.parentElement;
        if (parent) {
            const hasGridClass = parent.classList.contains("grid")
                || parent.classList.contains("erp-form-grid")
                || [...parent.classList].some(function (name) {
                    return name.indexOf("grid-cols-") === 0 || name.indexOf("erp-form-grid") === 0;
                });
            const isDisplayGrid = window.getComputedStyle && window.getComputedStyle(parent).display === "grid";
            if (hasGridClass || isDisplayGrid) {
                el.classList.add("col-span-full", "w-full");
                el.style.gridColumn = "1 / -1";
                el.style.width = "100%";
                break;
            }
        }
        el = parent;
    }
}

function preparedEditorHost(field) {
    const prev = field.previousElementSibling;
    if (prev && (prev.hasAttribute("data-html-notes") || prev.querySelector("[data-editor-mount]"))) {
        return prev;
    }
    return null;
}

function toHiddenNotesInput(field) {
    if (field instanceof HTMLInputElement && field.type === "hidden") {
        return field;
    }
    const hidden = document.createElement("input");
    hidden.type = "hidden";
    hidden.name = field.name;
    hidden.value = field.value || "";
    hidden.id = field.id || uniqueEditorId((field.name || "notes") + "-html");
    Array.from(field.attributes).forEach(function (attribute) {
        if (attribute.name === "x-model" || attribute.name.indexOf("x-model.") === 0) {
            hidden.setAttribute(attribute.name, attribute.value);
        }
    });
    field.replaceWith(hidden);
    return hidden;
}

function bindPreparedNotesEditors(root) {
    root.querySelectorAll("[data-html-notes]").forEach(function (container) {
        const hiddenId = container.getAttribute("data-hidden-id");
        const hidden = hiddenId ? document.getElementById(hiddenId) : container.nextElementSibling;
        if (!container.id) {
            container.id = uniqueEditorId((hidden && hidden.id ? hidden.id : "notes") + "-editor");
        }
        makeHostFullWidth(container);
        initDualEditor(container.id, hidden && hidden.id ? hidden.id : hidden);
    });
}

function wrapVisibleNotesFields(root) {
    const fields = root.querySelectorAll("textarea, input");
    fields.forEach(function (field) {
        if (!(field instanceof HTMLInputElement || field instanceof HTMLTextAreaElement)) {
            return;
        }
        if (!isRichTextFieldName(field.name) || field.dataset.htmlNotesBound === "1") {
            return;
        }
        if (field.closest("table, template")) {
            return;
        }
        if (field instanceof HTMLInputElement && field.type && field.type !== "text" && field.type !== "search") {
            return;
        }
        const host = preparedEditorHost(field);
        if (field.type === "hidden" && host) {
            field.dataset.htmlNotesBound = "1";
            if (!host.id) {
                host.id = uniqueEditorId(field.id + "-editor");
            }
            makeHostFullWidth(host);
            initDualEditor(host.id, field.id);
            return;
        }
        if (field.type === "hidden") {
            return;
        }
        const compact = field.tagName === "INPUT";
        const hidden = toHiddenNotesInput(field);
        hidden.dataset.htmlNotesBound = "1";
        const container = document.createElement("div");
        container.id = uniqueEditorId(hidden.id + "-editor");
        container.className = "col-span-full w-full";
        container.setAttribute("data-html-notes", "");
        container.setAttribute("data-hidden-id", hidden.id);
        hidden.parentNode.insertBefore(container, hidden);
        makeHostFullWidth(container);
        initDualEditor(container.id, hidden.id, {compact: compact});
    });
}

function enhanceHtmlNotes(root) {
    const scope = root && root.querySelectorAll ? root : document;
    bindPreparedNotesEditors(scope);
    wrapVisibleNotesFields(scope);
}

function startHtmlNotes() {
    enhanceHtmlNotes(document);
    document.body.addEventListener("htmx:afterSettle", function (event) {
        enhanceHtmlNotes(event.detail && event.detail.elt ? event.detail.elt : document);
    });
}

startHtmlNotes();

window.initDualEditor = initDualEditor;
window.enhanceHtmlNotes = enhanceHtmlNotes;
window.isNotesFieldName = isNotesFieldName;
window.isRichTextFieldName = isRichTextFieldName;
