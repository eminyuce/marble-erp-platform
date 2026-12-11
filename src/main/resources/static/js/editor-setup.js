// Notes editor. TinyMCE writes HTML into the hidden field; plain text still loads.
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
    const compact = value.replace(/\s+/g, "").toLowerCase();
    if (!compact || compact === "<p></p>" || compact === "<p><br></p>" || compact === "<p>&nbsp;</p>"
            || compact === "<p><brdata-mce-bogus=\"1\"></p>") {
        return "";
    }
    return value;
}

function escapeEditorText(value) {
    return String(value || "")
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;");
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

function tinymceBase() {
    const script = document.querySelector("script[src*='tinymce.min.js']");
    if (!script) {
        return "/vendor/tinymce";
    }
    return (script.getAttribute("src") || "").replace(/\/tinymce\.min\.js(?:\?.*)?$/, "");
}

function loadMentionPeople(query) {
    const url = "/admin/users/api/data?page=1&size=20&search=" + encodeURIComponent(query || "");
    return fetch(url, {credentials: "same-origin", headers: {"Accept": "application/json"}})
        .then(function (response) { return response.ok ? response.json() : {data: []}; })
        .then(function (body) {
            const rows = body && body.data ? body.data : [];
            return rows.map(function (user) {
                const label = user.fullName || [user.firstName, user.lastName].filter(Boolean).join(" ") || user.username;
                return {id: String(user.id || user.username || label), label: label || ""};
            }).filter(function (person) { return person.label; });
        })
        .catch(function () { return []; });
}

function loadHashtags(query) {
    const tags = ["blok", "plaka", "ocak", "fabrika", "atolye", "santiye", "fatura", "sevkiyat", "stok"];
    const needle = (query || "").toLocaleLowerCase("tr");
    const matches = tags.filter(function (tag) {
        return !needle || tag.indexOf(needle) >= 0;
    });
    if (needle && matches.indexOf(needle) < 0) {
        matches.unshift(needle);
    }
    return matches.slice(0, 8).map(function (tag) {
        return {id: tag, label: tag};
    });
}

function chipHtml(type, className, mark, label) {
    const safe = escapeEditorText(label);
    return "<span class=\"" + className + "\" data-type=\"" + type + "\" data-id=\"" + safe
        + "\" data-label=\"" + safe + "\">" + mark + safe + "</span>&nbsp;";
}

function bindTinySuggestions(editor) {
    editor.ui.registry.addAutocompleter("erpMentions", {
        trigger: "@",
        minChars: 1,
        columns: 1,
        fetch: function (pattern) {
            return loadMentionPeople(pattern).then(function (people) {
                return people.map(function (person) {
                    return {type: "autocompleteitem", value: person.label, text: person.label};
                });
            });
        },
        onAction: function (api, rng, value) {
            editor.selection.setRng(rng);
            editor.insertContent(chipHtml("mention", "erp-mention", "@", value));
            api.hide();
        }
    });
    editor.ui.registry.addAutocompleter("erpHashtags", {
        trigger: "#",
        minChars: 1,
        columns: 1,
        fetch: function (pattern) {
            return Promise.resolve(loadHashtags(pattern).map(function (tag) {
                return {type: "autocompleteitem", value: tag.label, text: "#" + tag.label};
            }));
        },
        onAction: function (api, rng, value) {
            editor.selection.setRng(rng);
            editor.insertContent(chipHtml("hashtag", "erp-hashtag", "#", value));
            api.hide();
        }
    });
}

function csrfHeaders() {
    const headers = {"Accept": "application/json"};
    const token = document.querySelector('meta[name="_csrf"]');
    const header = document.querySelector('meta[name="_csrf_header"]');
    if (token && header) {
        headers[header.getAttribute("content")] = token.getAttribute("content");
    }
    return headers;
}

function uploadEditorFile(file) {
    const body = new FormData();
    body.append("file", file, file.name || "image");
    return fetch("/api/v1/media/tinymce/upload", {
        method: "POST",
        credentials: "same-origin",
        headers: csrfHeaders(),
        body: body
    }).then(function (response) {
        return response.json().then(function (payload) {
            if (!response.ok || !payload || !payload.location) {
                const message = payload && (payload.detail || payload.message)
                    ? (payload.detail || payload.message)
                    : "Görsel yüklenemedi";
                throw new Error(message);
            }
            return payload.location;
        });
    });
}

function uploadTinyMceImage(blobInfo) {
    const file = new File([blobInfo.blob()], blobInfo.filename() || "image", {type: blobInfo.blob().type});
    return uploadEditorFile(file);
}

function chooseEditorImage() {
    return new Promise(function (resolve) {
        const input = document.createElement("input");
        input.type = "file";
        input.accept = "image/jpeg,image/png,image/webp,image/gif";
        input.addEventListener("change", function () {
            resolve(input.files && input.files[0] ? input.files[0] : null);
        });
        input.click();
    });
}

function htmlStillHasLocalImages(html) {
    return html.indexOf("data:image") >= 0 || html.indexOf("blob:") >= 0;
}

function mountTinyNotes(area, hidden, placeholder, compact) {
    if (!window.tinymce || typeof window.tinymce.init !== "function") {
        return null;
    }
    const base = tinymceBase();
    let editor = null;
    let pending = null;
    const handle = {
        getHTML: function () {
            return editor ? editor.getContent() : area.value;
        },
        setContent: function (html) {
            if (editor) {
                editor.setContent(html || "");
                return;
            }
            pending = html || "";
            area.value = pending;
        }
    };
    window.tinymce.init({
        target: area,
        license_key: "gpl",
        base_url: base,
        suffix: ".min",
        language: "tr",
        language_url: base + "/langs/tr.js",
        height: compact ? 240 : 480,
        menubar: "file edit view insert format tools table help",
        plugins: "advlist autolink lists link image charmap preview anchor searchreplace visualblocks code fullscreen insertdatetime media table help wordcount",
        toolbar: "undo redo | blocks | bold italic forecolor | alignleft aligncenter alignright alignjustify | bullist numlist outdent indent | link removeformat | help",
        toolbar_mode: "wrap",
        promotion: false,
        branding: true,
        statusbar: true,
        elementpath: true,
        resize: true,
        entity_encoding: "raw",
        convert_urls: false,
        relative_urls: false,
        remove_script_host: false,
        placeholder: placeholder || "Yazmaya başlayın…",
        automatic_uploads: true,
        images_reuse_filename: false,
        images_upload_credentials: true,
        paste_data_images: true,
        images_file_types: "jpeg,jpg,png,gif,webp",
        block_unsupported_drop: true,
        content_style: ".erp-mention{background:#dbeafe;color:#1e3a8a;font-weight:700;border-radius:6px;padding:0 4px}"
            + ".erp-hashtag{background:#d1fae5;color:#065f46;font-weight:700;border-radius:6px;padding:0 4px}",
        images_upload_handler: uploadTinyMceImage,
        file_picker_types: "image",
        file_picker_callback: function (callback, value, meta) {
            if (meta.filetype !== "image") {
                return;
            }
            chooseEditorImage().then(function (file) {
                if (!file) {
                    return;
                }
                return uploadEditorFile(file).then(function (location) {
                    callback(location, {alt: file.name});
                });
            }).catch(function () {
                window.alert("Görsel yüklenemedi.");
            });
        },
        setup: function (instance) {
            editor = instance;
            bindTinySuggestions(instance);
            const publish = function () {
                writeEditorHtml(hidden, instance.getContent());
            };
            instance.on("change input undo redo", publish);
            instance.on("init", function () {
                if (pending !== null) {
                    instance.setContent(pending);
                    pending = null;
                }
                publish();
            });
        }
    });
    return handle;
}

function initDualEditor(containerId, hiddenInputId, options) {
    const container = typeof containerId === "string" ? document.getElementById(containerId) : containerId;
    const hiddenInput = typeof hiddenInputId === "string" ? document.getElementById(hiddenInputId) : hiddenInputId;
    if (!container || !hiddenInput || container.dataset.editorReady === "1") {
        return;
    }
    const compact = !!(options && options.compact);
    const placeholder = options && options.placeholder ? options.placeholder : "Yazmaya başlayın…";
    container.dataset.editorReady = "1";
    makeHostFullWidth(container);
    container.innerHTML = "<div class=\"erp-notes-editor" + (compact ? " is-compact" : "") + "\">"
        + "<textarea data-editor-mount></textarea></div>";
    const area = container.querySelector("[data-editor-mount]");
    area.id = uniqueEditorId("notes-editor-field");
    area.value = hiddenInput.value || "";
    const editor = mountTinyNotes(area, hiddenInput, placeholder, compact);
    let writePlain = null;
    if (!editor) {
        const holder = document.createElement("div");
        area.replaceWith(holder);
        writePlain = mountPlainNotes(holder, hiddenInput);
    }
    hiddenInput.addEventListener("input", function () {
        if (hiddenInput.dataset.editorSyncing === "1") {
            return;
        }
        const next = hiddenInput.value || "";
        if (editor) {
            editor.setContent(next);
            return;
        }
        const holder = container.querySelector("[contenteditable]");
        if (holder) {
            holder.innerHTML = next;
        }
    });
    const form = hiddenInput.form;
    if (form) {
        form.addEventListener("submit", function (event) {
            if (!editor) {
                if (writePlain) {
                    writePlain();
                }
                return;
            }
            if (form.dataset.mediaReady === "1") {
                form.dataset.mediaReady = "";
                return;
            }
            const instance = window.tinymce && area.id ? window.tinymce.get(area.id) : null;
            if (!instance || typeof instance.uploadImages !== "function") {
                writeEditorHtml(hiddenInput, editor.getHTML());
                return;
            }
            event.preventDefault();
            Promise.resolve(instance.uploadImages()).then(function () {
                const html = instance.getContent();
                if (htmlStillHasLocalImages(html)) {
                    window.alert("Görsel yüklenemedi. Kayıt, görseller sunucuya geçmeden yapılmadı.");
                    return;
                }
                writeEditorHtml(hiddenInput, html);
                form.dataset.mediaReady = "1";
                if (typeof form.requestSubmit === "function") {
                    form.requestSubmit();
                } else {
                    form.submit();
                }
            }).catch(function () {
                window.alert("Görsel yüklenemedi. Kayıt, görseller sunucuya geçmeden yapılmadı.");
            });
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
        initDualEditor(container.id, hidden && hidden.id ? hidden.id : hidden, {
            placeholder: container.getAttribute("data-placeholder") || ""
        });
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
        const placeholder = field.getAttribute("placeholder") || "";
        const hidden = toHiddenNotesInput(field);
        hidden.dataset.htmlNotesBound = "1";
        const container = document.createElement("div");
        container.id = uniqueEditorId(hidden.id + "-editor");
        container.className = "col-span-full w-full";
        container.setAttribute("data-html-notes", "");
        container.setAttribute("data-hidden-id", hidden.id);
        hidden.parentNode.insertBefore(container, hidden);
        makeHostFullWidth(container);
        initDualEditor(container.id, hidden.id, {compact: compact, placeholder: placeholder});
    });
}

function enhanceHtmlNotes(root) {
    const scope = root && root.querySelectorAll ? root : document;
    bindPreparedNotesEditors(scope);
    wrapVisibleNotesFields(scope);
}

function releaseTinyEditors(root) {
    if (!window.tinymce || !root || !root.querySelectorAll) {
        return;
    }
    root.querySelectorAll("textarea").forEach(function (area) {
        const editor = window.tinymce.get(area.id);
        if (editor) {
            editor.remove();
        }
    });
}

function startHtmlNotes() {
    enhanceHtmlNotes(document);
    document.body.addEventListener("htmx:beforeSwap", function (event) {
        releaseTinyEditors(event.detail && event.detail.target);
    });
    document.body.addEventListener("htmx:afterSettle", function (event) {
        enhanceHtmlNotes(event.detail && event.detail.elt ? event.detail.elt : document);
    });
}

startHtmlNotes();

window.initDualEditor = initDualEditor;
window.enhanceHtmlNotes = enhanceHtmlNotes;
window.isNotesFieldName = isNotesFieldName;
window.isRichTextFieldName = isRichTextFieldName;
