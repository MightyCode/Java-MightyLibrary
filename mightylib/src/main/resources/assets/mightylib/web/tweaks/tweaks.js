// The tweaks of the engine in a browser: the same hierarchy | inspector as the debug window of the engine (command
// tweak window). Everything goes through the commands of the engine (tweak tree, set, reset, press), posted to
// /api/command; the changes come back by the events tweaks.changed and tweaks.tree (/api/events). The monitors of the
// node shown are read again 5 times per second while the page is visible (its values once per second). The state of the page (node chosen,
// folds, search, split) is kept in the localStorage of the browser.
'use strict';

(function () {
    const STORAGE = 'mightylib.tweaks';
    const SECTIONS = ['@settings', '@objects'];
    const MONITOR_PERIOD = 200;
    const VALUES_EVERY = 5;      // without monitors, the values are read every 5 periods

    const hierarchy = document.getElementById('hierarchy');
    const inspector = document.getElementById('inspector');
    const statusLine = document.getElementById('status');
    const searchField = document.getElementById('search');
    const connection = document.getElementById('connection');
    const separator = document.getElementById('separator');

    const state = loadState();
    let nodes = new Map();       // path -> node of the last tree read
    let version = -1;            // version of the tree in the engine: a change asks to draw the inspector again
    let shownPath = null;        // the node in the inspector
    let shownSearch = null;
    let controls = new Map();    // id of an entry -> its update(entry)
    let counts = new Map();      // path -> element of its count of values changed in the inspector
    let reloadTimer = null;
    let polling = false;

    // The token is in a cookie since the page was given: the address no longer shows it
    if (location.search.indexOf('token=') >= 0)
        history.replaceState(null, '', location.pathname);

    // ---- State of the page ----

    function loadState() {
        const fallback = {chosen: '@settings', unfolded: SECTIONS.slice(), folded: [], search: '', split: 35};
        try {
            const read = JSON.parse(localStorage.getItem(STORAGE));
            return read && typeof read === 'object' ? Object.assign(fallback, read) : fallback;
        } catch (e) {
            return fallback;
        }
    }

    function saveState() {
        try {
            localStorage.setItem(STORAGE, JSON.stringify(state));
        } catch (e) {
            // Private mode: the state is lost at the next visit
        }
    }

    function toggle(list, path) {
        const index = list.indexOf(path);
        if (index >= 0)
            list.splice(index, 1);
        else
            list.push(path);
        saveState();
    }

    // ---- Commands ----

    async function command(line) {
        const response = await fetch('/api/command', {
            method: 'POST',
            headers: {'Content-Type': 'text/plain; charset=utf-8'},
            body: line
        });
        if (response.status === 403)
            throw new Error('Refused by the engine: open again the address given by the command web');
        if (!response.ok)
            throw new Error('The engine answered ' + response.status);
        return response.json();
    }

    // A command of the user: its message in the status line, null when it could not be sent
    async function run(line) {
        try {
            const result = await command(line);
            showStatus(result.message || line, !result.success);
            if (!result.success)
                scheduleReload(0);
            return result;
        } catch (e) {
            showStatus(e.message, true);
            return null;
        }
    }

    function showStatus(text, error) {
        statusLine.textContent = text.split('\n')[0];
        statusLine.title = text;
        statusLine.classList.toggle('error', !!error);
    }

    function searchOption() {
        const words = state.search.trim().split(/\s+/);
        return words[0] ? ' --search ' + words[0] : '';
    }

    // ---- Tree ----

    function scheduleReload(delay) {
        if (reloadTimer !== null)
            return;
        reloadTimer = setTimeout(function () {
            reloadTimer = null;
            reload();
        }, delay);
    }

    async function reload() {
        let result;
        try {
            result = await command('tweak tree' + searchOption());
        } catch (e) {
            showStatus(e.message, true);
            return;
        }
        if (!result.success) {
            showStatus(result.message, true);
            return;
        }
        nodes = new Map();
        const sections = result.data.sections || [];
        sections.forEach(index);
        drawHierarchy(sections);

        const shown = nearestNode(state.chosen);
        const changed = result.data.version !== version || shown !== shownPath || state.search !== shownSearch;
        version = result.data.version;
        if (changed)
            drawInspector(shown);
        else
            updateInspector(nodes.get(shown));
    }

    function index(node) {
        nodes.set(node.path, node);
        (node.children || []).forEach(index);
    }

    // The node chosen, else its nearest ancestor that exists, else the first section
    function nearestNode(path) {
        let best = null;
        nodes.forEach(function (node, candidate) {
            if ((path === candidate || path.startsWith(candidate + '.') || path.startsWith(candidate + ':')
                || (candidate.endsWith(':') && path.startsWith(candidate)))
                && (best === null || candidate.length > best.length))
                best = candidate;
        });
        if (best !== null)
            return best;
        for (const section of SECTIONS) {
            const node = nodes.get(section);
            if (node && node.children.some(child => path.startsWith(child.path)))
                return section;
        }
        return nodes.has(SECTIONS[0]) ? SECTIONS[0] : (nodes.keys().next().value || null);
    }

    function choose(path) {
        state.chosen = path;
        saveState();
        drawHierarchy(Array.from(SECTIONS, p => nodes.get(p)).filter(Boolean));
        drawInspector(path);
    }

    // ---- Hierarchy ----

    function drawHierarchy(sections) {
        const scroll = hierarchy.scrollTop;
        hierarchy.textContent = '';
        sections.forEach(section => drawNode(section, 0));
        if (sections.length === 0)
            hierarchy.appendChild(element('div', 'empty', state.search ? 'Nothing found' : 'No tweak'));
        hierarchy.scrollTop = scroll;
    }

    function isUnfolded(path) {
        return state.search !== '' || state.unfolded.indexOf(path) >= 0;
    }

    function drawNode(node, depth) {
        const line = element('div', 'node' + (node.path === state.chosen ? ' chosen' : ''));
        line.style.paddingLeft = (4 + depth * 14) + 'px';
        const hasChildren = node.children && node.children.length > 0;
        const fold = element('span', 'fold', hasChildren ? (isUnfolded(node.path) ? 'v' : '>') : '');
        fold.addEventListener('click', function (event) {
            event.stopPropagation();
            if (hasChildren && state.search === '') {
                toggle(state.unfolded, node.path);
                drawHierarchy(Array.from(SECTIONS, p => nodes.get(p)).filter(Boolean));
            }
        });
        line.appendChild(fold);
        line.appendChild(element('span', 'name', node.name));
        if (node.changed > 0)
            line.appendChild(element('span', 'count', String(node.changed)));
        line.title = node.path;
        line.addEventListener('click', () => choose(node.path));
        hierarchy.appendChild(line);

        if (hasChildren && isUnfolded(node.path))
            node.children.forEach(child => drawNode(child, depth + 1));
    }

    // ---- Inspector ----

    function drawInspector(path) {
        shownPath = path;
        shownSearch = state.search;
        controls = new Map();
        counts = new Map();
        const scroll = inspector.scrollTop;
        inspector.textContent = '';
        const node = nodes.get(path);
        if (!node) {
            inspector.appendChild(element('div', 'empty', 'Choose a node in the hierarchy'));
            return;
        }

        const title = element('h2');
        title.appendChild(element('span', '', node.path.charAt(0) === '@' || node.path === node.name ? node.name
            : node.path));
        const count = element('span', 'count', node.changed > 0 ? String(node.changed) : '');
        counts.set(node.path, count);
        title.appendChild(count);
        title.appendChild(resetButton(node.path, 'reset all'));
        inspector.appendChild(title);
        drawContent(node, inspector);
        if ((node.entries || []).length === 0 && (node.children || []).length === 0)
            inspector.appendChild(element('div', 'empty', 'Nothing here'));
        inspector.scrollTop = scroll;
    }

    function drawContent(node, parent) {
        (node.entries || []).forEach(entry => parent.appendChild(drawEntry(entry)));
        (node.children || []).forEach(child => parent.appendChild(drawSection(child)));
    }

    function drawSection(node) {
        const folded = state.search === '' && state.folded.indexOf(node.path) >= 0;
        const section = element('div', 'section' + (folded ? ' folded' : ''));
        const title = element('div', 'title');
        title.appendChild(element('span', 'fold', folded ? '>' : 'v'));
        title.appendChild(element('span', 'name', node.name));
        const count = element('span', 'count', node.changed > 0 ? String(node.changed) : '');
        counts.set(node.path, count);
        title.appendChild(count);
        title.appendChild(resetButton(node.path, 'reset'));
        title.addEventListener('click', function () {
            if (state.search !== '')
                return;
            toggle(state.folded, node.path);
            const now = state.folded.indexOf(node.path) >= 0;
            section.classList.toggle('folded', now);
            title.firstChild.textContent = now ? '>' : 'v';
        });
        section.appendChild(title);
        const body = element('div', 'body');
        drawContent(node, body);
        section.appendChild(body);
        return section;
    }

    function resetButton(target, text) {
        const button = element('button', 'reset', text);
        button.title = 'Give back the defaults of the code: tweak reset ' + target;
        button.addEventListener('click', function (event) {
            event.stopPropagation();
            run('tweak reset ' + target).then(() => scheduleReload(0));
        });
        return button;
    }

    function drawEntry(entry) {
        if (entry.kind === 'monitor')
            return drawMonitor(entry);
        if (entry.kind === 'button')
            return drawButton(entry);
        return drawValue(entry);
    }

    function info(entry) {
        const parts = [];
        if (entry.description)
            parts.push(entry.description);
        if (entry.constraints)
            parts.push(entry.constraints);
        if (entry.site)
            parts.push(entry.site);
        const line = element('div', 'info', parts.join('  -  '));
        line.title = entry.id;
        return line;
    }

    function drawMonitor(entry) {
        const box = element('div', 'entry monitor');
        const label = element('div', 'label');
        label.appendChild(element('span', 'name', entry.name));
        const text = element('span', 'text', '-> ' + entry.value);
        label.appendChild(text);
        box.appendChild(label);
        box.appendChild(info(entry));
        controls.set(entry.id, read => { text.textContent = '-> ' + read.value; });
        return box;
    }

    function drawButton(entry) {
        const box = element('div', 'entry button');
        const control = element('div', 'control');
        const button = element('button', 'action', entry.name);
        const failure = element('span', 'failure', entry.failure || '');
        button.addEventListener('click', function () {
            run('tweak press ' + entry.id).then(function (result) {
                failure.textContent = result && !result.success ? result.message : '';
            });
        });
        control.appendChild(button);
        control.appendChild(failure);
        box.appendChild(control);
        box.appendChild(info(entry));
        controls.set(entry.id, read => { failure.textContent = read.failure || ''; });
        return box;
    }

    function drawValue(entry) {
        const box = element('div', 'entry value' + (entry.changed ? ' changed' : ''));
        const label = element('div', 'label');
        label.appendChild(element('span', 'name', entry.name));
        const text = element('span', 'text', '= ' + entry.value);
        label.appendChild(text);
        const reset = resetButton(entry.id, 'reset');
        reset.style.visibility = entry.changed ? 'visible' : 'hidden';
        label.appendChild(reset);
        box.appendChild(label);

        const control = element('div', 'control');
        const setControl = makeControl(entry, control);
        box.appendChild(control);
        box.appendChild(info(entry));

        controls.set(entry.id, function (read) {
            text.textContent = '= ' + read.value;
            box.classList.toggle('changed', !!read.changed);
            reset.style.visibility = read.changed ? 'visible' : 'hidden';
            // Not while the user edits it
            if (!control.contains(document.activeElement) && !control.dataset.dragging)
                setControl(read.value);
        });
        return box;
    }

    // The control of the type of the value in the box; returns the function that shows a value as text
    function makeControl(entry, control) {
        const set = value => send(entry.id, value);
        switch (entry.type) {
            case 'bool': {
                const box = input('checkbox');
                box.addEventListener('change', () => set(box.checked ? 'true' : 'false'));
                control.appendChild(box);
                return value => { box.checked = value === 'true'; };
            }
            case 'int':
            case 'float':
                return numberControl(entry, control, set);
            case 'enum': {
                const select = element('select');
                (entry.constraints || '').split('|').filter(Boolean).forEach(function (name) {
                    const option = element('option', '', name);
                    option.value = name;
                    select.appendChild(option);
                });
                select.addEventListener('change', () => set(select.value));
                control.appendChild(select);
                return value => { select.value = value; };
            }
            case 'vector2': {
                const x = input('number');
                const y = input('number');
                x.step = y.step = 'any';
                const changed = () => set(x.value + ' ' + y.value);
                x.addEventListener('change', changed);
                y.addEventListener('change', changed);
                control.appendChild(x);
                control.appendChild(y);
                return function (value) {
                    const parts = value.split(/\s+/);
                    x.value = parts[0];
                    y.value = parts[1];
                };
            }
            case 'color':
                return colorControl(control, set);
            default: {
                const field = input('text');
                field.className = 'wide';
                field.addEventListener('change', () => set(field.value));
                control.appendChild(field);
                return value => { field.value = value; };
            }
        }
    }

    // A slider and its field when the value has a range, a field alone otherwise
    function numberControl(entry, control, set) {
        const constraints = entry.constraints || '';
        const range = /^(\S+?)\.\.(\S+)/.exec(constraints);
        const step = /step (\S+)/.exec(constraints);
        const field = input('number');
        field.step = step ? step[1] : (entry.type === 'int' ? '1' : 'any');
        field.addEventListener('change', () => set(field.value));
        let slider = null;
        if (range) {
            slider = input('range');
            slider.min = range[1];
            slider.max = range[2];
            slider.step = step ? step[1] : (entry.type === 'int' ? '1' : String((range[2] - range[1]) / 1000));
            slider.addEventListener('pointerdown', () => { control.dataset.dragging = '1'; });
            slider.addEventListener('pointerup', () => { delete control.dataset.dragging; });
            slider.addEventListener('input', function () {
                field.value = slider.value;
                set(slider.value);
            });
            control.appendChild(slider);
        }
        control.appendChild(field);
        return function (value) {
            field.value = value;
            if (slider)
                slider.value = value;
        };
    }

    // The color by the picker of the browser, the alpha by a field: the value is "r g b a" from 0 to 1
    function colorControl(control, set) {
        const picker = input('color');
        const alpha = input('number');
        alpha.min = '0';
        alpha.max = '1';
        alpha.step = '0.01';
        const changed = function () {
            const hex = picker.value;
            const channel = i => Number((parseInt(hex.substr(1 + i * 2, 2), 16) / 255).toFixed(4));
            set(channel(0) + ' ' + channel(1) + ' ' + channel(2) + ' ' + alpha.value);
        };
        picker.addEventListener('input', changed);
        alpha.addEventListener('change', changed);
        control.appendChild(picker);
        control.appendChild(alpha);
        return function (value) {
            const parts = value.split(/\s+/).map(Number);
            const hex = parts.slice(0, 3).map(function (channel) {
                const byte = Math.max(0, Math.min(255, Math.round(channel * 255)));
                return (byte < 16 ? '0' : '') + byte.toString(16);
            }).join('');
            picker.value = '#' + hex;
            alpha.value = parts.length > 3 ? String(parts[3]) : '1';
        };
    }

    // The values of a slider dragged are sent one at a time, the last one kept while one is on its way
    const sending = new Map();

    function send(id, value) {
        if (sending.has(id)) {
            sending.set(id, value);
            return;
        }
        sending.set(id, null);
        run('tweak set ' + id + ' ' + value).then(function () {
            const next = sending.get(id);
            sending.delete(id);
            if (next !== null && next !== undefined)
                send(id, next);
        });
    }

    // The values and monitors of the node shown read again: the controls keep their place
    function updateInspector(node) {
        if (!node)
            return;
        const visit = function (current) {
            const count = counts.get(current.path);
            if (count)
                count.textContent = current.changed > 0 ? String(current.changed) : '';
            (current.entries || []).forEach(function (entry) {
                const update = controls.get(entry.id);
                if (update)
                    update(entry);
            });
            (current.children || []).forEach(visit);
        };
        visit(node);
    }

    function hasMonitors(node) {
        return !!node && ((node.entries || []).some(entry => entry.kind === 'monitor')
            || (node.children || []).some(hasMonitors));
    }

    // The monitors of the node shown, while the page is visible
    // The values too, at a slower pace when there is no monitor: a change the events did not tell (made in the game,
    // or before the stream was open) is seen without any interaction with the page
    let pollTicks = 0;

    async function pollMonitors() {
        if (polling || document.visibilityState !== 'visible' || shownPath === null)
            return;
        if (!hasMonitors(nodes.get(shownPath)) && ++pollTicks % VALUES_EVERY !== 0)
            return;
        polling = true;
        try {
            const result = await command('tweak tree ' + shownPath + searchOption());
            if (!result.success || result.data.version !== version)
                scheduleReload(0);
            else
                updateInspector(result.data.node);
        } catch (e) {
            // The engine stopped: the events say it
        } finally {
            polling = false;
        }
    }

    // ---- Events of the engine ----

    function listen() {
        const events = new EventSource('/api/events?topics=tweaks');
        events.addEventListener('open', function () {
            connection.textContent = 'connected';
            connection.className = 'on';
            scheduleReload(0);
        });
        events.addEventListener('error', function () {
            connection.textContent = 'disconnected';
            connection.className = 'off';
        });
        events.addEventListener('tweaks.changed', function (event) {
            const changed = JSON.parse(event.data);
            const update = controls.get(changed.id);
            if (update)
                update({value: changed.value, changed: changed.changed});
            // The counts of the nodes
            scheduleReload(300);
        });
        events.addEventListener('tweaks.tree', () => scheduleReload(100));
    }

    // ---- Page ----

    function element(tag, className, text) {
        const made = document.createElement(tag);
        if (className)
            made.className = className;
        if (text !== undefined)
            made.textContent = text;
        return made;
    }

    function input(type) {
        const made = document.createElement('input');
        made.type = type;
        return made;
    }

    function setSplit(percent) {
        state.split = Math.max(15, Math.min(70, percent));
        document.documentElement.style.setProperty('--split', state.split + '%');
    }

    separator.addEventListener('pointerdown', function (event) {
        separator.setPointerCapture(event.pointerId);
        const move = e => setSplit(e.clientX / window.innerWidth * 100);
        separator.addEventListener('pointermove', move);
        separator.addEventListener('pointerup', function up() {
            separator.removeEventListener('pointermove', move);
            separator.removeEventListener('pointerup', up);
            saveState();
        });
    });

    let searchTimer = null;
    searchField.value = state.search;
    searchField.addEventListener('input', function () {
        clearTimeout(searchTimer);
        searchTimer = setTimeout(function () {
            state.search = searchField.value;
            saveState();
            reload();
        }, 200);
    });

    setSplit(state.split);
    listen();
    reload();
    setInterval(pollMonitors, MONITOR_PERIOD);
})();
