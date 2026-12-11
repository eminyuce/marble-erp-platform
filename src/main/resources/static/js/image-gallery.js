(function () {
    var layer = null;
    var items = [];
    var index = 0;
    var lastFocus = null;

    function usableImageUrl(src) {
        if (!src) {
            return "";
        }
        if (src.indexOf("http://") === 0 || src.indexOf("https://") === 0
                || src.indexOf("blob:") === 0 || src.indexOf("/") === 0) {
            return src;
        }
        return "";
    }

    function rootOf(element) {
        return element.closest("[data-erp-gallery-root]") || document.body;
    }

    function readItem(element) {
        var image = element.querySelector("img");
        var src = usableImageUrl(element.getAttribute("data-erp-gallery-src"));
        if (!src && image) {
            src = usableImageUrl(image.getAttribute("src") || image.src);
        }
        if (!src) {
            src = usableImageUrl(element.getAttribute("href"));
        }
        var name = element.getAttribute("data-erp-gallery-name");
        if (!name && image) {
            name = image.getAttribute("alt");
        }
        if (!name) {
            name = (element.textContent || "").trim();
        }
        var root = rootOf(element);
        var title = element.getAttribute("data-erp-gallery-title") || root.getAttribute("data-erp-gallery-title") || "Fotoğraflar";
        return { src: src, name: name || "Görsel", title: title };
    }

    function collect(element) {
        var root = rootOf(element);
        var nodes = root.querySelectorAll("[data-erp-gallery], [data-erp-gallery-src]");
        var list = [];
        var start = 0;
        var seen = {};
        for (var i = 0; i < nodes.length; i++) {
            var item = readItem(nodes[i]);
            if (!item.src) {
                continue;
            }
            var key = nodes[i].getAttribute("data-file-id") || item.src;
            if (Object.prototype.hasOwnProperty.call(seen, key)) {
                if (nodes[i] === element) {
                    start = seen[key];
                }
                continue;
            }
            if (nodes[i] === element) {
                start = list.length;
            }
            seen[key] = list.length;
            list.push(item);
        }
        return { list: list, start: start };
    }

    function ensureLayer() {
        if (layer) {
            return layer;
        }
        layer = document.createElement("div");
        layer.className = "erp-gallery";
        layer.hidden = true;
        layer.innerHTML =
            '<div class="erp-gallery__backdrop" data-erp-gallery-close></div>' +
            '<div class="erp-gallery__dialog" role="dialog" aria-modal="true" aria-label="Fotoğraf galerisi">' +
            '<header class="erp-gallery__header">' +
            '<h2 class="erp-gallery__title"></h2>' +
            '<button type="button" class="erp-gallery__close" data-erp-gallery-close aria-label="Kapat">×</button>' +
            '</header>' +
            '<div class="erp-gallery__stage">' +
            '<button type="button" class="erp-gallery__nav erp-gallery__nav--prev" data-erp-gallery-prev aria-label="Önceki görsel" title="Önceki">&lt;</button>' +
            '<img class="erp-gallery__image" alt="">' +
            '<button type="button" class="erp-gallery__nav erp-gallery__nav--next" data-erp-gallery-next aria-label="Sonraki görsel" title="Sonraki">&gt;</button>' +
            '</div>' +
            '<footer class="erp-gallery__footer">' +
            '<span class="erp-gallery__count"></span>' +
            '<span class="erp-gallery__name"></span>' +
            '</footer></div>';
        document.body.appendChild(layer);
        layer.addEventListener("click", function (event) {
            if (event.target.closest("[data-erp-gallery-close]")) {
                close();
            } else if (event.target.closest("[data-erp-gallery-prev]")) {
                step(-1);
            } else if (event.target.closest("[data-erp-gallery-next]")) {
                step(1);
            }
        });
        return layer;
    }

    function render() {
        var box = ensureLayer();
        var item = items[index];
        if (!item) {
            close();
            return;
        }
        var image = box.querySelector(".erp-gallery__image");
        var title = box.querySelector(".erp-gallery__title");
        var count = box.querySelector(".erp-gallery__count");
        var name = box.querySelector(".erp-gallery__name");
        image.src = item.src;
        image.alt = item.name;
        title.textContent = item.title;
        count.textContent = (index + 1) + " / " + items.length;
        name.textContent = item.name;
        var single = items.length < 2;
        box.querySelector("[data-erp-gallery-prev]").hidden = single;
        box.querySelector("[data-erp-gallery-next]").hidden = single;
    }

    function openAt(element) {
        var found = collect(element);
        if (!found.list.length) {
            return;
        }
        items = found.list;
        index = found.start;
        lastFocus = document.activeElement;
        var box = ensureLayer();
        render();
        box.hidden = false;
        document.body.classList.add("erp-gallery-open");
        var closeButton = box.querySelector(".erp-gallery__close");
        if (closeButton) {
            closeButton.focus();
        }
    }

    function close() {
        if (!layer || layer.hidden) {
            return;
        }
        layer.hidden = true;
        var image = layer.querySelector(".erp-gallery__image");
        if (image) {
            image.removeAttribute("src");
        }
        document.body.classList.remove("erp-gallery-open");
        if (lastFocus && typeof lastFocus.focus === "function") {
            lastFocus.focus();
        }
    }

    function step(delta) {
        if (items.length < 2) {
            return;
        }
        index = (index + delta + items.length) % items.length;
        render();
    }

    document.addEventListener("click", function (event) {
        if (event.defaultPrevented || event.button !== 0) {
            return;
        }
        if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) {
            return;
        }
        var trigger = event.target.closest("[data-erp-gallery], [data-erp-gallery-src]");
        if (!trigger) {
            return;
        }
        event.preventDefault();
        openAt(trigger);
    }, true);

    document.addEventListener("keydown", function (event) {
        if (!layer || layer.hidden) {
            return;
        }
        if (event.key === "Escape") {
            event.preventDefault();
            event.stopPropagation();
            close();
        } else if (event.key === "ArrowLeft") {
            event.preventDefault();
            event.stopPropagation();
            step(-1);
        } else if (event.key === "ArrowRight") {
            event.preventDefault();
            event.stopPropagation();
            step(1);
        }
    }, true);

    var touchStartX = null;
    document.addEventListener("touchstart", function (event) {
        if (!layer || layer.hidden || !event.touches || event.touches.length !== 1) {
            touchStartX = null;
            return;
        }
        if (!event.target.closest(".erp-gallery")) {
            return;
        }
        touchStartX = event.touches[0].clientX;
    }, { passive: true });

    document.addEventListener("touchend", function (event) {
        if (touchStartX == null || !layer || layer.hidden || !event.changedTouches) {
            return;
        }
        var delta = event.changedTouches[0].clientX - touchStartX;
        touchStartX = null;
        if (delta > 50) {
            step(-1);
        } else if (delta < -50) {
            step(1);
        }
    }, { passive: true });

    window.erpOpenImageGallery = openAt;
    window.erpImageGalleryIsImage = function (name, type) {
        if (type && String(type).indexOf("image/") === 0) {
            return true;
        }
        return /\.(jpe?g|png|gif|webp|svg)$/i.test(name || "");
    };
})();
