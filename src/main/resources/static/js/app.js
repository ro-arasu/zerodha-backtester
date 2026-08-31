const card = document.getElementById("download-card");
let logSeq = 0;

if (card) {
    refresh();
}

async function refresh() {
    const running = await pollProgress();
    await pollLogs();
    if (running) {
        setTimeout(refresh, 1500);
    } else if (card.dataset.running === "true") {
        card.dataset.running = "false";
        const button = card.querySelector("button[type=submit]");
        if (button) {
            button.disabled = false;
        }
    }
}

async function pollProgress() {
    try {
        const snap = await fetch("/api/download/progress").then((res) => res.json());
        const bar = document.getElementById("bar");
        if (bar) {
            bar.style.width = (snap.percent || 0) + "%";
        }
        setText("status", snap.status || "");
        setText("message", snap.message || "");
        setText("current", snap.currentRange || "—");
        setText("chunks", (snap.chunksDone || 0) + " / " + (snap.chunksTotal || 0));
        setText("written", (snap.candlesWritten || 0).toLocaleString());
        fillList("errors", snap.errors || []);
        return snap.status === "RUNNING";
    } catch (e) {
        setText("message", e.message);
        return false;
    }
}

async function pollLogs() {
    const terminal = document.getElementById("terminal");
    if (!terminal) {
        return;
    }
    try {
        const batch = await fetch("/api/download/logs?since=" + logSeq).then((res) => res.json());
        const lines = batch.lines || [];
        if (batch.lastSeq < logSeq) {
            terminal.innerHTML = "";
        }
        logSeq = batch.lastSeq || 0;
        if (!lines.length) {
            return;
        }
        const empty = document.getElementById("terminal-empty");
        if (empty) {
            empty.remove();
        }
        const follow = document.getElementById("follow");
        for (const line of lines) {
            const row = document.createElement("div");
            row.className = "terminal-line " + (line.level || "INFO").toLowerCase();
            row.innerHTML = '<span class="ts">' + escapeHtml(line.time) + "</span>"
                + '<span class="lvl">' + escapeHtml(line.level) + "</span>"
                + '<span class="txt">' + escapeHtml(line.text) + "</span>";
            terminal.appendChild(row);
        }
        while (terminal.childElementCount > 4000) {
            terminal.removeChild(terminal.firstElementChild);
        }
        if (!follow || follow.checked) {
            terminal.scrollTop = terminal.scrollHeight;
        }
    } catch (e) {
        setText("message", e.message);
    }
}

function fillList(id, items) {
    const el = document.getElementById(id);
    if (!el) {
        return;
    }
    el.innerHTML = items.map((item) => "<li>" + escapeHtml(item) + "</li>").join("");
}

function setText(id, value) {
    const el = document.getElementById(id);
    if (el) {
        el.textContent = value;
    }
}

function escapeHtml(value) {
    return String(value)
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;");
}

if (Array.isArray(window.CANDLES) && window.CANDLES.length && document.getElementById("chart")) {
    drawChart(document.getElementById("chart"), window.CANDLES);
}

function drawChart(container, candles) {
    const canvas = document.createElement("canvas");
    const width = Math.max(container.clientWidth, 640);
    const height = 240;
    canvas.width = width;
    canvas.height = height;
    container.appendChild(canvas);
    const ctx = canvas.getContext("2d");
    const closes = candles.map((c) => c.close);
    const min = Math.min(...closes);
    const max = Math.max(...closes);
    const pad = 16;
    ctx.fillStyle = "#0e1730";
    ctx.fillRect(0, 0, width, height);
    ctx.beginPath();
    ctx.strokeStyle = "#3dffb0";
    ctx.lineWidth = 1.5;
    closes.forEach((close, i) => {
        const x = pad + (i / Math.max(closes.length - 1, 1)) * (width - pad * 2);
        const y = height - pad - ((close - min) / Math.max(max - min, 1e-9)) * (height - pad * 2);
        if (i === 0) {
            ctx.moveTo(x, y);
        } else {
            ctx.lineTo(x, y);
        }
    });
    ctx.stroke();
}
