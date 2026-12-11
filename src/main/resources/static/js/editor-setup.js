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

function editorIcon(command, label, icon) {
    return "<button type=\"button\" class=\"erp-rte__icon\" data-editor-command=\"" + command
        + "\" aria-label=\"" + label + "\" title=\"" + label + "\"><i data-lucide=\"" + icon + "\"></i></button>";
}

function editorChromeHtml() {
    return ""
        + "<div class=\"erp-rte__menu\" role=\"menubar\">"
        + "<details><summary>Düzen</summary><div class=\"erp-rte__drop\">"
        + "<button type=\"button\" data-editor-command=\"undo\">Geri al</button>"
        + "<button type=\"button\" data-editor-command=\"redo\">Yinele</button>"
        + "<button type=\"button\" data-editor-command=\"clear\">Biçimi temizle</button>"
        + "</div></details>"
        + "<details><summary>Ekle</summary><div class=\"erp-rte__drop\">"
        + "<button type=\"button\" data-editor-command=\"link\">Bağlantı</button>"
        + "<button type=\"button\" data-editor-command=\"image\">Görsel</button>"
        + "<button type=\"button\" data-editor-command=\"table\">Tablo</button>"
        + "<button type=\"button\" data-editor-command=\"rule\">Yatay çizgi</button>"
        + "<button type=\"button\" data-editor-command=\"mention\">Bahset</button>"
        + "<button type=\"button\" data-editor-command=\"hashtag\">Etiket</button>"
        + "</div></details>"
        + "<details><summary>Biçim</summary><div class=\"erp-rte__drop\">"
        + "<button type=\"button\" data-editor-command=\"bold\">Kalın</button>"
        + "<button type=\"button\" data-editor-command=\"italic\">İtalik</button>"
        + "<button type=\"button\" data-editor-command=\"underline\">Altı çizili</button>"
        + "<button type=\"button\" data-editor-command=\"strike\">Üstü çizili</button>"
        + "<button type=\"button\" data-editor-command=\"paragraph\">Paragraf</button>"
        + "<button type=\"button\" data-editor-command=\"h2\">Başlık 2</button>"
        + "<button type=\"button\" data-editor-command=\"h3\">Başlık 3</button>"
        + "<button type=\"button\" data-editor-command=\"blockquote\">Alıntı</button>"
        + "</div></details>"
        + "<details><summary>Tablo</summary><div class=\"erp-rte__drop\">"
        + "<button type=\"button\" data-editor-command=\"table\">Tablo ekle</button>"
        + "<button type=\"button\" data-editor-command=\"table-header\">Başlık satırı</button>"
        + "<button type=\"button\" data-editor-command=\"row-after\">Satır ekle</button>"
        + "<button type=\"button\" data-editor-command=\"row-delete\">Satırı sil</button>"
        + "<button type=\"button\" data-editor-command=\"col-after\">Sütun ekle</button>"
        + "<button type=\"button\" data-editor-command=\"col-delete\">Sütunu sil</button>"
        + "<button type=\"button\" data-editor-command=\"table-delete\">Tabloyu sil</button>"
        + "</div></details>"
        + "</div>"
        + "<div class=\"erp-rte__row\">"
        + editorIcon("undo", "Geri al", "undo-2")
        + editorIcon("redo", "Yinele", "redo-2")
        + "<span class=\"erp-rte__gap\"></span>"
        + editorIcon("bold", "Kalın", "bold")
        + editorIcon("italic", "İtalik", "italic")
        + editorIcon("underline", "Altı çizili", "underline")
        + editorIcon("strike", "Üstü çizili", "strikethrough")
        + "<span class=\"erp-rte__gap\"></span>"
        + "<select data-editor-font aria-label=\"Yazı tipi\">"
        + "<option value=\"\">Yazı tipi</option>"
        + "<option value=\"Helvetica, Arial, sans-serif\">Helvetica</option>"
        + "<option value=\"Inter, Arial, sans-serif\">Inter</option>"
        + "<option value=\"Georgia, serif\">Georgia</option>"
        + "<option value=\"Times New Roman, Times, serif\">Times</option>"
        + "<option value=\"Courier New, Courier, monospace\">Courier</option>"
        + "</select>"
        + "<select data-editor-size aria-label=\"Yazı boyutu\">"
        + "<option value=\"\">Boyut</option>"
        + "<option value=\"10pt\">10pt</option>"
        + "<option value=\"12pt\">12pt</option>"
        + "<option value=\"14pt\">14pt</option>"
        + "<option value=\"18pt\">18pt</option>"
        + "<option value=\"24pt\">24pt</option>"
        + "<option value=\"36pt\">36pt</option>"
        + "</select>"
        + "<select data-editor-block aria-label=\"Paragraf biçimi\">"
        + "<option value=\"paragraph\">Paragraf</option>"
        + "<option value=\"h2\">Başlık 2</option>"
        + "<option value=\"h3\">Başlık 3</option>"
        + "<option value=\"blockquote\">Alıntı</option>"
        + "</select>"
        + "<span class=\"erp-rte__gap\"></span>"
        + editorIcon("align-left", "Sola hizala", "align-left")
        + editorIcon("align-center", "Ortala", "align-center")
        + editorIcon("align-right", "Sağa hizala", "align-right")
        + editorIcon("align-justify", "İki yana yasla", "align-justify")
        + "</div>"
        + "<div class=\"erp-rte__row\">"
        + editorIcon("outdent", "Girintiyi azalt", "outdent")
        + editorIcon("indent", "Girintiyi artır", "indent")
        + "<span class=\"erp-rte__gap\"></span>"
        + editorIcon("bullet", "Madde listesi", "list")
        + editorIcon("ordered", "Numaralı liste", "list-ordered")
        + editorIcon("task", "Görev listesi", "list-checks")
        + editorIcon("blockquote", "Alıntı", "quote")
        + "<span class=\"erp-rte__gap\"></span>"
        + "<span class=\"erp-rte__swatches\" aria-label=\"Yazı rengi\">"
        + "<button type=\"button\" data-editor-color=\"#0f172a\" style=\"background:#0f172a\" title=\"Siyah\"></button>"
        + "<button type=\"button\" data-editor-color=\"#b91c1c\" style=\"background:#b91c1c\" title=\"Kırmızı\"></button>"
        + "<button type=\"button\" data-editor-color=\"#1d4ed8\" style=\"background:#1d4ed8\" title=\"Mavi\"></button>"
        + "<button type=\"button\" data-editor-color=\"#047857\" style=\"background:#047857\" title=\"Yeşil\"></button>"
        + "</span>"
        + editorIcon("clear", "Biçimi temizle", "remove-formatting")
        + editorIcon("link", "Bağlantı", "link")
        + editorIcon("image", "Görsel", "image")
        + editorIcon("table", "Tablo", "table")
        + editorIcon("rule", "Yatay çizgi", "minus")
        + editorIcon("mention", "Bahset", "at-sign")
        + editorIcon("hashtag", "Etiket", "hash")
        + "</div>";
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

function chipSuggestion(character, nodeType, loader, keyName) {
    return {
        char: character,
        pluginKey: new window.ErpTipTap.PluginKey(keyName),
        items: function (props) {
            return loader(props.query);
        },
        command: function (commandProps) {
            const props = commandProps.props;
            commandProps.editor.chain().focus().insertContentAt(commandProps.range, [
                {type: nodeType, attrs: {id: props.id, label: props.label}},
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
            api.TextStyle,
            api.FontFamily,
            api.FontSize,
            api.Color,
            api.BackgroundColor,
            api.Typography,
            api.TextAlign.configure({types: ["heading", "paragraph"]}),
            api.TaskList,
            api.TaskItem.configure({nested: true}),
            api.Table.configure({resizable: true}),
            api.TableRow,
            api.TableHeader,
            api.TableCell,
            api.Image.configure({allowBase64: true}),
            api.Placeholder.configure({placeholder: placeholder || "Yazmaya başlayın…"}),
            api.CharacterCount,
            api.Mention.configure({
                HTMLAttributes: {class: "erp-mention"},
                suggestion: chipSuggestion("@", "mention", loadMentionPeople, "mention")
            }),
            api.Hashtag.configure({
                HTMLAttributes: {class: "erp-hashtag"},
                suggestion: chipSuggestion("#", "hashtag", loadHashtags, "hashtag")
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
    } else if (command === "align-justify") {
        chain.setTextAlign("justify").run();
    } else if (command === "indent") {
        chain.sinkListItem("listItem").run();
    } else if (command === "outdent") {
        chain.liftListItem("listItem").run();
    } else if (command === "row-after") {
        chain.addRowAfter().run();
    } else if (command === "row-delete") {
        chain.deleteRow().run();
    } else if (command === "col-after") {
        chain.addColumnAfter().run();
    } else if (command === "col-delete") {
        chain.deleteColumn().run();
    } else if (command === "table-header") {
        chain.toggleHeaderRow().run();
    } else if (command === "table-delete") {
        chain.deleteTable().run();
    } else if (command === "rule") {
        chain.setHorizontalRule().run();
    } else if (command === "table") {
        chain.insertTable({rows: 3, cols: 3, withHeaderRow: true}).run();
    }
}

function editorPath(editor) {
    if (editor.isActive("heading", {level: 2})) {
        return "h2";
    }
    if (editor.isActive("heading", {level: 3})) {
        return "h3";
    }
    if (editor.isActive("blockquote")) {
        return "blockquote";
    }
    if (editor.isActive("table")) {
        return "table";
    }
    if (editor.isActive("bulletList") || editor.isActive("taskList")) {
        return "ul";
    }
    if (editor.isActive("orderedList")) {
        return "ol";
    }
    return "p";
}

function syncEditorSelects(container, editor) {
    const style = editor.getAttributes("textStyle") || {};
    const font = container.querySelector("[data-editor-font]");
    const size = container.querySelector("[data-editor-size]");
    const block = container.querySelector("[data-editor-block]");
    if (font && document.activeElement !== font) {
        font.value = style.fontFamily || "";
    }
    if (size && document.activeElement !== size) {
        size.value = style.fontSize || "";
    }
    if (block && document.activeElement !== block) {
        if (editor.isActive("heading", {level: 2})) {
            block.value = "h2";
        } else if (editor.isActive("heading", {level: 3})) {
            block.value = "h3";
        } else if (editor.isActive("blockquote")) {
            block.value = "blockquote";
        } else {
            block.value = "paragraph";
        }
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
    const font = toolbar.querySelector("[data-editor-font]");
    const size = toolbar.querySelector("[data-editor-size]");
    const block = toolbar.querySelector("[data-editor-block]");
    if (font) {
        font.addEventListener("change", function () {
            if (!font.value) {
                editor.chain().focus().unsetFontFamily().run();
                return;
            }
            editor.chain().focus().setFontFamily(font.value).run();
        });
    }
    if (size) {
        size.addEventListener("change", function () {
            if (!size.value) {
                editor.chain().focus().unsetFontSize().run();
                return;
            }
            editor.chain().focus().setFontSize(size.value).run();
        });
    }
    if (block) {
        block.addEventListener("change", function () {
            const chain = editor.chain().focus();
            if (block.value === "h2") {
                chain.setHeading({level: 2}).run();
            } else if (block.value === "h3") {
                chain.setHeading({level: 3}).run();
            } else if (block.value === "blockquote") {
                chain.setNode("blockquote").run();
            } else {
                chain.setParagraph().run();
            }
        });
    }
    toolbar.querySelectorAll("[data-editor-color]").forEach(function (swatch) {
        swatch.addEventListener("click", function (event) {
            event.preventDefault();
            editor.chain().focus().setColor(swatch.getAttribute("data-editor-color")).run();
        });
    });
    toolbar.querySelectorAll("[data-editor-command]").forEach(function (button) {
        button.addEventListener("click", function (event) {
            event.preventDefault();
            const menu = button.closest("details");
            if (menu) {
                menu.removeAttribute("open");
            }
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
            if (command === "mention" || command === "hashtag") {
                const label = window.prompt(command === "hashtag" ? "Etiket" : "Bahsedilecek kişi");
                if (!label || !label.trim()) {
                    return;
                }
                const name = label.trim().replace(/^[#@]/, "");
                const type = command === "hashtag" ? "hashtag" : "mention";
                editor.chain().focus().insertContent([
                    {type: type, attrs: {id: name, label: name}},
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
        + "<div class=\"erp-notes-editor erp-rte" + (compact ? " is-compact" : "") + "\">"
        + editorChromeHtml()
        + "<div data-editor-mount></div>"
        + "<div class=\"erp-rte__status\">"
        + "<span data-editor-path>p</span>"
        + "<span data-editor-count>0 kelime</span>"
        + "</div>"
        + "</div>";
    const holder = container.querySelector("[data-editor-mount]");
    const count = container.querySelector("[data-editor-count]");
    const path = container.querySelector("[data-editor-path]");
    const editor = mountTipTapNotes(holder, hiddenInput, placeholder, function (current) {
        const storage = current.storage && current.storage.characterCount;
        const words = storage && storage.words ? storage.words() : 0;
        const characters = storage && storage.characters ? storage.characters() : 0;
        if (count) {
            count.textContent = words + " kelime · " + characters + " karakter";
        }
        if (path) {
            path.textContent = editorPath(current);
        }
        syncEditorSelects(container, current);
        markActiveTools(container, current);
    });
    if (window.lucide) {
        window.lucide.createIcons();
    }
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
