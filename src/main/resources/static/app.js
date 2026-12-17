"use strict";

/* PeopleDesk frontend: plain JavaScript, no build step.
   Talks to the Spring Boot REST API under /api/employees. */

const API = "/api/employees";
const PAGE_SIZE = 8;

const state = {
    page: 0,
    sortBy: "name",
    direction: "asc",
    search: "",
    department: "",
    editingId: null,
    deleteTarget: null,
    hues: new Map(),
    ribbonShown: false
};

const $ = (selector) => document.querySelector(selector);
const money = new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", maximumFractionDigits: 0 });
const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

/* ---------- Small helpers ---------- */

// Builds DOM nodes with textContent only, so user data can never inject HTML (XSS-safe).
function el(tag, props = {}, ...children) {
    const node = document.createElement(tag);
    for (const [key, value] of Object.entries(props)) {
        if (value === undefined || value === null || value === false) continue;
        if (key === "class") node.className = value;
        else if (key === "text") node.textContent = value;
        else if (key === "hue") node.style.setProperty("--h", value);
        else if (key.startsWith("on")) node.addEventListener(key.slice(2), value);
        else node.setAttribute(key, value === true ? "" : value);
    }
    for (const child of children) {
        if (child !== null && child !== undefined) node.append(child);
    }
    return node;
}

function hueOf(text) {
    let hash = 0;
    for (const ch of text) hash = (hash * 31 + ch.charCodeAt(0)) >>> 0;
    return hash % 360;
}

function hueFor(department) {
    return state.hues.has(department) ? state.hues.get(department) : hueOf(department);
}

function initials(name) {
    const parts = name.trim().split(/\s+/).filter(Boolean);
    if (parts.length === 0) return "?";
    const last = parts.length > 1 ? parts[parts.length - 1][0] : "";
    return (parts[0][0] + last).toUpperCase();
}

function formatDate(iso) {
    const [year, month, day] = iso.split("-").map(Number);
    return new Date(year, month - 1, day).toLocaleDateString("en-IN", {
        day: "numeric", month: "short", year: "numeric"
    });
}

function todayLocal() {
    const now = new Date();
    const month = String(now.getMonth() + 1).padStart(2, "0");
    const day = String(now.getDate()).padStart(2, "0");
    return `${now.getFullYear()}-${month}-${day}`;
}

function countUp(node, target, format = (n) => String(Math.round(n))) {
    const from = Number(node.dataset.value || 0);
    node.dataset.value = String(target);
    cancelAnimationFrame(node._frame);
    if (reduceMotion || from === target) {
        node.textContent = format(target);
        return;
    }
    const start = performance.now();
    const duration = 700;
    const tick = (now) => {
        const progress = Math.min((now - start) / duration, 1);
        const eased = 1 - Math.pow(1 - progress, 3);
        node.textContent = format(from + (target - from) * eased);
        if (progress < 1) node._frame = requestAnimationFrame(tick);
    };
    node._frame = requestAnimationFrame(tick);
}

function toast(message, kind = "success") {
    const node = el("div", { class: `toast ${kind}`, role: kind === "error" ? "alert" : "status", text: message });
    $("#toasts").append(node);
    setTimeout(() => node.remove(), kind === "error" ? 6000 : 3200);
}

async function api(path = "", options = {}) {
    let response;
    try {
        response = await fetch(API + path, { headers: { "Content-Type": "application/json" }, ...options });
    } catch (error) {
        throw new Error("Cannot reach the server. Check that the application is running.");
    }
    if (!response.ok) {
        let message = "Something went wrong. Try again.";
        try {
            const body = await response.json();
            if (body.message) message = body.message;
        } catch (error) { /* keep the default message */ }
        throw new Error(message);
    }
    return response.status === 204 ? null : response.json();
}

/* ---------- Theme ---------- */

function applyTheme(theme) {
    document.documentElement.dataset.theme = theme;
    $("#theme-toggle").setAttribute("aria-label", theme === "dark" ? "Switch to light mode" : "Switch to dark mode");
    try { localStorage.setItem("theme", theme); } catch (error) { /* storage can be blocked */ }
}

/* ---------- Stats, ribbon and department filter ---------- */

async function loadStats() {
    try {
        const stats = await api("/stats");
        const entries = Object.entries(stats.departmentBreakdown);

        countUp($("#n-people"), stats.totalEmployees);
        $("#w-people").textContent = stats.totalEmployees === 1 ? "person" : "people";
        countUp($("#n-depts"), entries.length);
        $("#w-depts").textContent = entries.length === 1 ? "department" : "departments";
        countUp($("#stat-average"), Number(stats.averageSalary), (n) => money.format(n));
        countUp($("#stat-payroll"), Number(stats.totalPayroll), (n) => money.format(n));
        countUp($("#stat-highest"), Number(stats.highestSalary), (n) => money.format(n));

        // Give each department a stable, well spread colour (golden angle on the hue wheel)
        state.hues = new Map(entries.map(([name], index) => [name, (225 + index * 137.508) % 360]));
        if (state.department && !state.hues.has(state.department)) state.department = "";

        renderDepartmentOptions(entries.map(([name]) => name));
        renderRibbon(entries);
        syncDepartmentUI();
    } catch (error) {
        toast(error.message, "error");
    }
}

function renderDepartmentOptions(names) {
    const select = $("#department-filter");
    select.replaceChildren(
        el("option", { value: "", text: "All departments" }),
        ...names.map((name) => el("option", { value: name, text: name }))
    );
    $("#dept-options").replaceChildren(...names.map((name) => el("option", { value: name })));
}

function renderRibbon(entries) {
    const ribbon = $("#ribbon");
    const legend = $("#ribbon-legend");
    ribbon.replaceChildren();
    legend.replaceChildren();

    if (entries.length === 0) {
        ribbon.append(el("p", { class: "ribbon-empty", text: "Departments appear here once you add employees." }));
        return;
    }

    if (!state.ribbonShown) {
        state.ribbonShown = true;
        ribbon.classList.add("intro");
        setTimeout(() => ribbon.classList.remove("intro"), 1600);
    }

    entries.forEach(([name, count], index) => {
        const hue = state.hues.get(name);

        const segment = el("button", {
            class: "seg", type: "button", tabindex: "-1", hue,
            "data-dept": name, "aria-pressed": "false", title: `${name}: ${count}`,
            onclick: () => toggleDepartment(name)
        }, String(count));
        segment.style.flexGrow = String(count);
        segment.style.setProperty("--i", String(index));
        ribbon.append(segment);

        legend.append(el("li", {},
            el("button", {
                class: "legend-item", type: "button", hue,
                "data-dept": name, "aria-pressed": "false",
                onclick: () => toggleDepartment(name)
            },
            el("span", { class: "dot" }),
            name,
            el("span", { class: "legend-count", text: String(count) }))
        ));
    });
}

function syncDepartmentUI() {
    $("#ribbon").classList.toggle("has-filter", Boolean(state.department));
    document.querySelectorAll("[data-dept]").forEach((node) => {
        node.setAttribute("aria-pressed", String(node.dataset.dept === state.department));
    });
    $("#department-filter").value = state.department;
}

function toggleDepartment(name) {
    state.department = state.department === name ? "" : name;
    state.page = 0;
    syncDepartmentUI();
    loadEmployees();
}

/* ---------- Directory table ---------- */

function renderSkeleton() {
    const body = $("#rows");
    body.replaceChildren();
    for (let i = 0; i < 6; i++) {
        body.append(el("tr", { class: "skeleton-row" },
            ...[0, 1, 2, 3, 4, 5].map(() => el("td", {}, el("span", { class: "bar" })))));
    }
}

function rowFor(employee) {
    const hue = hueFor(employee.department);
    return el("tr", {},
        el("td", {}, el("div", { class: "person" },
            el("span", { class: "avatar", hue, "aria-hidden": "true", text: initials(employee.name) }),
            el("div", {},
                el("div", { class: "person-name", text: employee.name }),
                el("div", { class: "person-email", text: employee.email })))),
        el("td", {}, el("span", { class: "chip", hue }, el("span", { class: "dot" }), employee.department)),
        el("td", { class: "col-title", text: employee.jobTitle }),
        el("td", { class: "num", text: money.format(Number(employee.salary)) }),
        el("td", { class: "col-joined", text: formatDate(employee.joiningDate) }),
        el("td", {}, el("div", { class: "row-actions" },
            el("button", {
                class: "btn btn-ghost", type: "button", text: "Edit",
                "aria-label": `Edit ${employee.name}`, onclick: () => openEdit(employee)
            }),
            el("button", {
                class: "btn btn-ghost danger", type: "button", text: "Delete",
                "aria-label": `Delete ${employee.name}`, onclick: () => askDelete(employee)
            })))
    );
}

function renderEmpty() {
    const hasFilters = Boolean(state.search || state.department);
    $("#empty").replaceChildren(
        el("p", { class: "empty-title", text: hasFilters ? "No one matches those filters" : "No employees yet" }),
        el("p", {
            class: "empty-hint",
            text: hasFilters
                ? "Try a different search, or clear the filters to see everyone."
                : "Add the first employee to start building the directory."
        }),
        hasFilters
            ? el("button", { class: "btn btn-secondary", type: "button", text: "Clear filters", onclick: clearFilters })
            : el("button", { class: "btn btn-primary", type: "button", text: "Add employee", onclick: openAdd })
    );
}

function renderPager(data) {
    const total = data.totalElements;
    const from = total === 0 ? 0 : data.page * data.size + 1;
    const to = Math.min((data.page + 1) * data.size, total);
    $("#range").textContent = total === 0 ? "" : `Showing ${from} to ${to} of ${total}`;
    $("#page-label").textContent = `Page ${data.page + 1} of ${data.totalPages}`;
    $("#prev").disabled = data.page <= 0;
    $("#next").disabled = data.page + 1 >= data.totalPages;
    $("#pager-controls").hidden = data.totalPages <= 1;
}

function syncSortUI() {
    document.querySelectorAll("th[data-sort]").forEach((th) => {
        const active = th.dataset.sort === state.sortBy;
        th.setAttribute("aria-sort", active ? (state.direction === "asc" ? "ascending" : "descending") : "none");
    });
    // Keep the small-screen sort dropdown in step with the column headers
    const select = $("#sort-select");
    const current = `${state.sortBy}:${state.direction}`;
    if ([...select.options].some((option) => option.value === current)) select.value = current;
}

async function loadEmployees() {
    const params = new URLSearchParams({
        page: state.page,
        size: PAGE_SIZE,
        sortBy: state.sortBy,
        direction: state.direction,
        search: state.search,
        department: state.department
    });
    try {
        const data = await api("?" + params.toString());

        // Deleted the last row on the last page: step back one page
        if (data.content.length === 0 && state.page > 0 && data.totalPages > 0) {
            state.page = data.totalPages - 1;
            return loadEmployees();
        }

        const body = $("#rows");
        body.replaceChildren(...data.content.map(rowFor));
        $("#table").hidden = data.content.length === 0;
        $("#empty").hidden = data.content.length > 0;
        if (data.content.length === 0) renderEmpty();
        renderPager(data);
    } catch (error) {
        $("#rows").replaceChildren();
        toast(error.message, "error");
    }
}

async function refresh() {
    await loadStats();      // first, so department colours are ready for the table
    await loadEmployees();
}

function clearFilters() {
    state.search = "";
    state.department = "";
    state.page = 0;
    $("#search").value = "";
    syncDepartmentUI();
    loadEmployees();
}

/* ---------- Add and edit ---------- */

const employeeDialog = $("#employee-dialog");
const employeeForm = $("#employee-form");
const deleteDialog = $("#delete-dialog");

function showFormError(message) {
    const box = $("#form-error");
    box.textContent = message;
    box.hidden = false;
}

function openAdd() {
    state.editingId = null;
    employeeForm.reset();
    $("#form-error").hidden = true;
    $("#dialog-title").textContent = "Add employee";
    $("#save-btn").textContent = "Add employee";
    employeeDialog.showModal();
}

function openEdit(employee) {
    state.editingId = employee.id;
    employeeForm.reset();
    $("#form-error").hidden = true;
    $("#f-name").value = employee.name;
    $("#f-email").value = employee.email;
    $("#f-department").value = employee.department;
    $("#f-title").value = employee.jobTitle;
    $("#f-salary").value = employee.salary;
    $("#f-date").value = employee.joiningDate;
    $("#dialog-title").textContent = "Edit employee";
    $("#save-btn").textContent = "Save changes";
    employeeDialog.showModal();
}

employeeForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    const editing = state.editingId !== null;
    const payload = {
        name: $("#f-name").value.trim(),
        email: $("#f-email").value.trim(),
        department: $("#f-department").value.trim(),
        jobTitle: $("#f-title").value.trim(),
        salary: Number($("#f-salary").value),
        joiningDate: $("#f-date").value
    };

    const saveButton = $("#save-btn");
    saveButton.disabled = true;
    try {
        await api(editing ? `/${state.editingId}` : "", {
            method: editing ? "PUT" : "POST",
            body: JSON.stringify(payload)
        });
        employeeDialog.close();
        toast(editing ? "Changes saved" : "Employee added");
        await refresh();
    } catch (error) {
        showFormError(error.message);
    } finally {
        saveButton.disabled = false;
    }
});

/* ---------- Delete ---------- */

function askDelete(employee) {
    state.deleteTarget = employee;
    $("#delete-text").textContent = `${employee.name} will be removed from the directory. This cannot be undone.`;
    deleteDialog.showModal();
}

$("#confirm-delete").addEventListener("click", async () => {
    const target = state.deleteTarget;
    if (!target) return;
    try {
        await api(`/${target.id}`, { method: "DELETE" });
        deleteDialog.close();
        toast("Employee deleted");
        await refresh();
    } catch (error) {
        deleteDialog.close();
        toast(error.message, "error");
    }
});

// Clicking the dimmed backdrop closes the delete confirmation
deleteDialog.addEventListener("click", (event) => {
    if (event.target === deleteDialog) deleteDialog.close();
});

document.querySelectorAll("[data-close]").forEach((button) => {
    button.addEventListener("click", () => button.closest("dialog").close());
});

/* ---------- Events ---------- */

$("#add-btn").addEventListener("click", openAdd);

$("#theme-toggle").addEventListener("click", () => {
    applyTheme(document.documentElement.dataset.theme === "dark" ? "light" : "dark");
});

let searchTimer;
$("#search").addEventListener("input", (event) => {
    clearTimeout(searchTimer);
    searchTimer = setTimeout(() => {
        state.search = event.target.value.trim();
        state.page = 0;
        loadEmployees();
    }, 300);
});

$("#department-filter").addEventListener("change", (event) => {
    state.department = event.target.value;
    state.page = 0;
    syncDepartmentUI();
    loadEmployees();
});

document.querySelectorAll("th[data-sort]").forEach((th) => {
    th.querySelector(".sort").addEventListener("click", () => {
        const field = th.dataset.sort;
        if (state.sortBy === field) {
            state.direction = state.direction === "asc" ? "desc" : "asc";
        } else {
            state.sortBy = field;
            state.direction = "asc";
        }
        state.page = 0;
        syncSortUI();
        loadEmployees();
    });
});

$("#sort-select").addEventListener("change", (event) => {
    const [field, direction] = event.target.value.split(":");
    state.sortBy = field;
    state.direction = direction;
    state.page = 0;
    syncSortUI();
    loadEmployees();
});

$("#prev").addEventListener("click", () => { state.page -= 1; loadEmployees(); });
$("#next").addEventListener("click", () => { state.page += 1; loadEmployees(); });

/* ---------- Start ---------- */

applyTheme(document.documentElement.dataset.theme === "dark" ? "dark" : "light");
$("#f-date").max = todayLocal();
syncSortUI();
renderSkeleton();
refresh();
