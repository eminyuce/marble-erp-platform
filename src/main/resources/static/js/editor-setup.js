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

function editorToolbarHtml() {
    const tools = [
        ["bold", "Kalın", "<strong>B</strong>"],
        ["italic", "İtalik", "<em>I</em>"],
        ["underline", "Altı çizili", "<u>U</u>"],
        ["strike", "Üstü çizili", "<s>S</s>"],
        ["clear", "Biçimi temizle", "Temizle"],
        ["undo", "Geri al", "Geri"],
        ["redo", "Yinele", "İleri"],
        ["h2", "Başlık 2", "H2"],
        ["h3", "Başlık 3", "H3"],
        ["paragraph", "Paragraf", "P"],
        ["bullet", "Madde listesi", "• Liste"],
        ["ordered", "Numaralı liste", "1. Liste"],
        ["task", "Görev listesi", "☐ Görev"],
        ["blockquote", "Alıntı", "Alıntı"],
        ["link", "Bağlantı", "Bağlantı"],
        ["align-left", "Sola hizala", "Sol"],
        ["align-center", "Ortala", "Orta"],
        ["align-right", "Sağa hizala", "Sağ"],
        ["rule", "Yatay çizgi", "Çizgi"],
        ["table", "Tablo", "Tablo"],
        ["image", "Görsel", "Görsel"],
        ["mention", "Bahset", "@"]
    ];
    return tools.map(function (tool) {
        return "<button type=\"button\" data-editor-command=\"" + tool[0]
            + "\" aria-label=\"" + tool[1] + "\" title=\"" + tool[1] + "\">" + tool[2] + "</button>";
    }).join("");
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

function mentionSuggestion() {
    return {
        char: "@",
        items: function (props) {
            return loadMentionPeople(props.query);
        },
        command: function (commandProps) {
            const props = commandProps.props;
            commandProps.editor.chain().focus().insertContentAt(commandProps.range, [
                {type: "mention", attrs: {id: props.id, label: props.label}},
                {type: "text", text: " "}
            ]).run();
        },
        render: function () {
            let popup = null;
            const paint = function (props) {
                if (!popup) {
                    return;
                }
                popup.innerHTML = "";
                (props.items || []).forEach(function (item) {
                    const button = document.createElement("button");
                    button.type = "button";
                    button.textContent = item.label;
                    button.addEventListener("mousedown", function (event) {
                        event.preventDefault();
                        props.command(item);
                    });
                    popup.appendChild(button);
                });
                const rect = props.clientRect ? props.clientRect() : null;
                if (rect) {
                    popup.style.left = rect.left + "px";
                    popup.style.top = (rect.bottom + 4) + "px";
                }
            };
            return {
                onStart: function (props) {
                    popup = document.createElement("div");
                    popup.className = "erp-mention-popup";
                    document.body.appendChild(popup);
                    paint(props);
                },
                onUpdate: paint,
                onKeyDown: function (props) {
                    if (props.event.key === "Escape" && popup) {
                        popup.remove();
                        return true;
                    }
                    return false;
                },
                onExit: function () {
                    if (popup) {
                        popup.remove();
                        popup = null;
                    }
                }
            };
        }
    };
}

function mountTipTapNotes(holder, hidden, placeholder, onCount) {
    const api = window.ErpTipTap;
    if (!api || typeof api.Editor !== "function" || !api.StarterKit) {
        return null;
    }
    const editor = new api.Editor({
        element: holder,
        extensions: [
            api.StarterKit.configure({heading: {levels: [2, 3]}}),
            api.TextAlign.configure({types: ["heading", "paragraph"]}),
            api.TaskList,
            api.TaskItem.configure({nested: true}),
            api.Table.configure({resizable: false}),
            api.TableRow,
            api.TableHeader,
            api.TableCell,
            api.Image.configure({allowBase64: true}),
            api.Placeholder.configure({placeholder: placeholder || "Yazmaya başlayın…"}),
            api.CharacterCount,
            api.Mention.configure({
                HTMLAttributes: {class: "erp-mention"},
                suggestion: mentionSuggestion()
            })
        ],
        content: hidden.value || "",
        editorProps: {
            attributes: {
                class: "erp-notes-editor__body"
            }
        },
        onUpdate: function (update) {
            writeEditorHtml(hidden, update.editor.getHTML());
            if (onCount) {
                onCount(update.editor);
            }
        },
        onSelectionUpdate: function (update) {
            if (onCount) {
                onCount(update.editor);
            }
        }
    });
    holder.querySelector(".ProseMirror");
    if (onCount) {
        onCount(editor);
    }
    return editor;
}

function runEditorCommand(editor, command) {
    const chain = editor.chain().focus();
    if (command === "bold") {
        chain.toggleBold().run();
    } else if (command === "italic") {
        chain.toggleItalic().run();
    } else if (command === "underline") {
        chain.toggleUnderline().run();
    } else if (command === "strike") {
        chain.toggleStrike().run();
    } else if (command === "clear") {
        chain.unsetAllMarks().clearNodes().run();
    } else if (command === "undo") {
        chain.undo().run();
    } else if (command === "redo") {
        chain.redo().run();
    } else if (command === "h2") {
        chain.toggleHeading({level: 2}).run();
    } else if (command === "h3") {
        chain.toggleHeading({level: 3}).run();
    } else if (command === "paragraph") {
        chain.setParagraph().run();
    } else if (command === "bullet") {
        chain.toggleBulletList().run();
    } else if (command === "ordered") {
        chain.toggleOrderedList().run();
    } else if (command === "task") {
        chain.toggleTaskList().run();
    } else if (command === "blockquote") {
        chain.toggleBlockquote().run();
    } else if (command === "align-left") {
        chain.setTextAlign("left").run();
    } else if (command === "align-center") {
        chain.setTextAlign("center").run();
    } else if (command === "align-right") {
        chain.setTextAlign("right").run();
    } else if (command === "rule") {
        chain.setHorizontalRule().run();
    } else if (command === "table") {
        chain.insertTable({rows: 3, cols: 3, withHeaderRow: true}).run();
    }
}

function markActiveTools(container, editor) {
    container.querySelectorAll("[data-editor-command]").forEach(function (button) {
        const command = button.getAttribute("data-editor-command");
        let active = false;
        if (command === "bold") {
            active = editor.isActive("bold");
        } else if (command === "italic") {
            active = editor.isActive("italic");
        } else if (command === "underline") {
            active = editor.isActive("underline");
        } else if (command === "strike") {
            active = editor.isActive("strike");
        } else if (command === "h2") {
            active = editor.isActive("heading", {level: 2});
        } else if (command === "h3") {
            active = editor.isActive("heading", {level: 3});
        } else if (command === "paragraph") {
            active = editor.isActive("paragraph");
        } else if (command === "bullet") {
            active = editor.isActive("bulletList");
        } else if (command === "ordered") {
            active = editor.isActive("orderedList");
        } else if (command === "task") {
            active = editor.isActive("taskList");
        } else if (command === "blockquote") {
            active = editor.isActive("blockquote");
        } else if (command === "link") {
            active = editor.isActive("link");
        } else if (command === "align-left") {
            active = editor.isActive({textAlign: "left"});
        } else if (command === "align-center") {
            active = editor.isActive({textAlign: "center"});
        } else if (command === "align-right") {
            active = editor.isActive({textAlign: "right"});
        }
        button.classList.toggle("is-active", active);
    });
}

function bindEditorToolbar(toolbar, editor) {
    const file = document.createElement("input");
    file.type = "file";
    file.accept = "image/*";
    file.hidden = true;
    toolbar.appendChild(file);
    file.addEventListener("change", function () {
        const image = file.files && file.files[0];
        file.value = "";
        if (!image) {
            return;
        }
        const reader = new FileReader();
        reader.onload = function () {
            editor.chain().focus().setImage({src: String(reader.result)}).run();
        };
        reader.readAsDataURL(image);
    });
    toolbar.querySelectorAll("[data-editor-command]").forEach(function (button) {
        button.addEventListener("click", function (event) {
            event.preventDefault();
            const command = button.getAttribute("data-editor-command");
            if (command === "link") {
                const previous = editor.getAttributes("link").href || "";
                const href = window.prompt("Bağlantı adresi", previous);
                if (href === null) {
                    return;
                }
                if (href.trim() === "") {
                    editor.chain().focus().unsetLink().run();
                    return;
                }
                editor.chain().focus().setLink({href: href.trim()}).run();
                return;
            }
            if (command === "image") {
                file.click();
                return;
            }
            if (command === "mention") {
                const label = window.prompt("Bahsedilecek kişi");
                if (!label || !label.trim()) {
                    return;
                }
                const name = label.trim();
                editor.chain().focus().insertContent([
                    {type: "mention", attrs: {id: name, label: name}},
                    {type: "text", text: " "}
                ]).run();
                return;
            }
            runEditorCommand(editor, command);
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
    const placeholder = options && options.placeholder ? options.placeholder : "Yazmaya başlayın…";
    container.dataset.editorReady = "1";
    makeHostFullWidth(container);
    container.innerHTML = ""
        + "<div class=\"erp-notes-editor" + (compact ? " is-compact" : "") + "\">"
        + "<div data-editor-mount></div>"
        + "<div class=\"erp-notes-editor__bar\" role=\"toolbar\" aria-label=\"Not biçimi\">"
        + editorToolbarHtml()
        + "</div>"
        + "<div class=\"erp-notes-editor__meta\"><span data-editor-count>0 karakter</span></div>"
        + "</div>";
    const holder = container.querySelector("[data-editor-mount]");
    const count = container.querySelector("[data-editor-count]");
    const editor = mountTipTapNotes(holder, hiddenInput, placeholder, function (current) {
        const storage = current.storage && current.storage.characterCount;
        const characters = storage && storage.characters ? storage.characters() : 0;
        if (count) {
            count.textContent = characters + " karakter";
        }
        markActiveTools(container, current);
    });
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
