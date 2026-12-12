// Visible Turkish entry for money, quantity and dates. The named field stays machine-readable.
function turkishFractionDigits(input) {
    const step = input.getAttribute("step");
    if (step && step !== "any") {
        const dot = step.indexOf(".");
        if (dot < 0) {
            return 0;
        }
        return step.length - dot - 1;
    }
    const name = ((input.name || "") + " " + (input.id || "")).toLowerCase();
    if (/price|cost|amount|value|tutar|bedel|fiyat|ucret|fee|salary|total/.test(name)) {
        return 2;
    }
    return null;
}

function formatTurkishField(value, digits) {
    if (value === undefined || value === null || String(value).trim() === "") {
        return "";
    }
    if (typeof window.formatTurkishNumber !== "function") {
        return String(value);
    }
    return window.formatTurkishNumber(value, digits);
}

function canonicalNumber(value) {
    if (value === undefined || value === null || String(value).trim() === "") {
        return "";
    }
    const parsed = window.parseDisplayNumber(String(value));
    if (!isFinite(parsed)) {
        return "";
    }
    return String(parsed);
}

function machineNumber(value) {
    if (typeof value === "number" && isFinite(value)) {
        return String(value);
    }
    const raw = String(value == null ? "" : value).trim();
    if (raw === "") {
        return "";
    }
    if (/^-?\d+(\.\d+)?$/.test(raw)) {
        const parsed = parseFloat(raw);
        if (!isFinite(parsed)) {
            return "";
        }
        return String(parsed);
    }
    return canonicalNumber(raw);
}

function formatTurkishDate(iso) {
    if (!iso) {
        return "";
    }
    const match = String(iso).trim().match(/^(\d{4})-(\d{2})-(\d{2})/);
    if (!match) {
        return String(iso);
    }
    return match[3] + "." + match[2] + "." + match[1];
}

function canonicalDate(value) {
    const text = String(value || "").trim();
    const turkish = text.match(/^(\d{1,2})\.(\d{1,2})\.(\d{4})$/);
    if (turkish) {
        const day = turkish[1].padStart(2, "0");
        const month = turkish[2].padStart(2, "0");
        return turkish[3] + "-" + month + "-" + day;
    }
    const iso = text.match(/^(\d{4})-(\d{2})-(\d{2})/);
    if (iso) {
        return iso[1] + "-" + iso[2] + "-" + iso[3];
    }
    return "";
}

function moveBindingAttributes(from, to) {
    Array.from(from.attributes).forEach(function (attribute) {
        if (attribute.name === "x-model" || attribute.name.indexOf("x-model.") === 0
                || attribute.name === "x-ref") {
            to.setAttribute(attribute.name, attribute.value);
            from.removeAttribute(attribute.name);
        }
    });
}

function skipTurkishInput(input) {
    if (!input || input.dataset.turkishReady === "1" || input.dataset.turkish === "off") {
        return true;
    }
    if (input.closest(".erp-data-grid, .tabulator, [data-turkish-skip]")) {
        return true;
    }
    return false;
}

function bindTurkishNumber(input) {
    if (skipTurkishInput(input) || input.type !== "number") {
        return;
    }
    const digits = turkishFractionDigits(input);
    const hidden = document.createElement("input");
    hidden.type = "hidden";
    hidden.value = machineNumber(input.value);
    if (input.name) {
        hidden.name = input.name;
        input.removeAttribute("name");
    }
    moveBindingAttributes(input, hidden);
    input.type = "text";
    input.inputMode = digits === 0 ? "numeric" : "decimal";
    input.autocomplete = "off";
    input.dataset.turkishReady = "1";
    input.dataset.turkishKind = "number";
    if (digits !== null) {
        input.dataset.turkishDigits = String(digits);
    }
    input.value = formatTurkishField(hidden.value, digits);
    input._turkishHidden = hidden;
    input.insertAdjacentElement("afterend", hidden);

    const syncHidden = function () {
        hidden.value = canonicalNumber(input.value);
        hidden.dispatchEvent(new Event("input", {bubbles: true}));
    };
    input.addEventListener("input", syncHidden);
    input.addEventListener("change", syncHidden);
    input.addEventListener("blur", function () {
        const currentDigits = input.dataset.turkishDigits === undefined
            ? null
            : Number(input.dataset.turkishDigits);
        input.value = formatTurkishField(hidden.value, Number.isNaN(currentDigits) ? digits : currentDigits);
    });
    hidden.addEventListener("input", function () {
        if (document.activeElement === input) {
            return;
        }
        const currentDigits = input.dataset.turkishDigits === undefined ? digits : Number(input.dataset.turkishDigits);
        input.value = formatTurkishField(hidden.value, currentDigits);
    });
}

function bindTurkishDate(input) {
    if (skipTurkishInput(input) || input.type !== "date") {
        return;
    }
    const hidden = document.createElement("input");
    hidden.type = "hidden";
    hidden.value = canonicalDate(input.value);
    if (input.name) {
        hidden.name = input.name;
        input.removeAttribute("name");
    }
    moveBindingAttributes(input, hidden);
    input.type = "text";
    input.inputMode = "numeric";
    input.autocomplete = "off";
    input.placeholder = input.placeholder || "gg.aa.yyyy";
    input.dataset.turkishReady = "1";
    input.dataset.turkishKind = "date";
    input.value = formatTurkishDate(hidden.value);
    input._turkishHidden = hidden;
    input.insertAdjacentElement("afterend", hidden);
    const syncHidden = function () {
        hidden.value = canonicalDate(input.value);
        hidden.dispatchEvent(new Event("input", {bubbles: true}));
    };
    input.addEventListener("change", syncHidden);
    input.addEventListener("blur", function () {
        hidden.value = canonicalDate(input.value);
        input.value = formatTurkishDate(hidden.value);
    });
}

function enhanceTurkishInputs(root) {
    const scope = root && root.querySelectorAll ? root : document;
    scope.querySelectorAll("input[type='number']").forEach(bindTurkishNumber);
    scope.querySelectorAll("input[type='date']").forEach(bindTurkishDate);
}

function writeTurkishInput(input, value) {
    if (!input) {
        return;
    }
    const hidden = input._turkishHidden;
    if (!hidden) {
        input.value = value == null ? "" : String(value);
        return;
    }
    if (input.dataset.turkishKind === "date") {
        hidden.value = canonicalDate(value);
        input.value = formatTurkishDate(hidden.value);
        return;
    }
    const digits = input.dataset.turkishDigits === undefined ? null : Number(input.dataset.turkishDigits);
    hidden.value = machineNumber(value);
    input.value = formatTurkishField(hidden.value, digits);
}

function startTurkishInputs() {
    enhanceTurkishInputs(document);
    document.body.addEventListener("htmx:afterSettle", function (event) {
        enhanceTurkishInputs(event.detail && event.detail.elt ? event.detail.elt : document);
    });
}

startTurkishInputs();

window.enhanceTurkishInputs = enhanceTurkishInputs;
window.writeTurkishInput = writeTurkishInput;
