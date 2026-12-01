"use strict";

var API_URL = "/fcgi-bin/lab2.jar";

var xInput = document.getElementById("xInput");
var yCheckboxes = Array.prototype.slice.call(
  document.querySelectorAll('input[name="y"]'),
);
var yCheckboxesBox = document.getElementById("yCheckboxes");
var rInput = document.getElementById("rInput");
var xError = document.getElementById("xError");
var yError = document.getElementById("yError");
var rError = document.getElementById("rError");
var submitBtn = document.getElementById("submitBtn");
var requestStatus = document.getElementById("requestStatus");
var resultsBody = document.getElementById("resultsBody");
var canvas = document.getElementById("canvasBox");
var ctx = canvas.getContext("2d");
var historyEntries = [];
var requestPending = false;

function parseDecimal(raw) {
  var normalized = raw.trim().replace(",", ".");
  if (!/^-?\d+(\.\d+)?$/.test(normalized)) return null;

  var parts = normalized.split(".");
  var coefficient = BigInt(parts.join(""));
  var limit = 3n * 10n ** BigInt(parts[1] ? parts[1].length : 0);
  return { raw: raw, inRange: coefficient >= -limit && coefficient <= limit };
}

function selectedY() {
  return yCheckboxes.filter(function (checkbox) {
    return checkbox.checked;
  }).map(function (checkbox) {
    return checkbox.value;
  });
}

function validateX() {
  var raw = xInput.value;
  var value = parseDecimal(raw);

  if (raw.trim() === "") {
    xInput.classList.remove("invalid");
    xError.textContent = "";
    return null;
  }
  if (value === null) {
    xInput.classList.add("invalid");
    xError.textContent = "Допустимо только число (например: -1.5)";
    return null;
  }
  if (!value.inRange) {
    xInput.classList.add("invalid");
    xError.textContent = "X должен быть в диапазоне от -3 до 3";
    return null;
  }

  xInput.classList.remove("invalid");
  xError.textContent = "";
  return value.raw;
}

function validateY() {
  var value = selectedY();
  if (value.length === 0) {
    yCheckboxesBox.classList.add("invalid");
    yError.textContent = "Выберите хотя бы одно значение Y";
    return value;
  }
  yCheckboxesBox.classList.remove("invalid");
  yError.textContent = "";
  return value;
}

function validateR() {
  var value = rInput.value;
  var allowed = ["1", "1.5", "2", "2.5", "3"];
  if (allowed.indexOf(value) === -1) {
    rError.textContent = "Выберите допустимое значение R";
    return null;
  }
  rError.textContent = "";
  return value;
}

function validateAll(showEmptyErrors) {
  var x = validateX();
  var y = showEmptyErrors ? validateY() : selectedY();
  var r = validateR();
  var ok = x !== null && y.length > 0 && r !== null;
  submitBtn.disabled = requestPending || !ok;
  return {
    x: x,
    y: y,
    r: r,
    ok: ok,
  };
}

xInput.addEventListener("input", function () {
  validateAll(false);
});

yCheckboxes.forEach(function (checkbox) {
  checkbox.addEventListener("change", function () {
    validateAll(true);
  });
});

rInput.addEventListener("change", function () {
  validateAll(false);
  drawGraph();
});

function drawGraph() {
  var r = Number(rInput.value) || 3;
  var width = canvas.width;
  var height = canvas.height;
  var centerX = width / 2;
  var centerY = height / 2;
  // При любом R в Canvas помещаются все допустимые X и Y.
  var scale = (Math.min(width, height) / 2 - 18) / 5;

  ctx.clearRect(0, 0, width, height);
  ctx.fillStyle = "#4a90d9";

  ctx.fillRect(centerX - r * scale, centerY, r * scale, r * scale);

  ctx.beginPath();
  ctx.moveTo(centerX - r * scale, centerY);
  ctx.lineTo(centerX, centerY);
  ctx.lineTo(centerX, centerY - (r / 2) * scale);
  ctx.closePath();
  ctx.fill();

  ctx.beginPath();
  ctx.moveTo(centerX, centerY);
  ctx.lineTo(centerX, centerY - (r / 2) * scale);
  ctx.arc(
    centerX,
    centerY,
    (r / 2) * scale,
    -Math.PI / 2,
    0,
    false,
  );
  ctx.closePath();
  ctx.fill();

  ctx.strokeStyle = "#333";
  ctx.lineWidth = 1;
  ctx.beginPath();
  ctx.moveTo(10, centerY);
  ctx.lineTo(width - 10, centerY);
  ctx.lineTo(width - 18, centerY - 4);
  ctx.moveTo(width - 10, centerY);
  ctx.lineTo(width - 18, centerY + 4);
  ctx.moveTo(centerX, height - 10);
  ctx.lineTo(centerX, 10);
  ctx.lineTo(centerX - 4, 18);
  ctx.moveTo(centerX, 10);
  ctx.lineTo(centerX + 4, 18);
  ctx.stroke();

  drawLabels(centerX, centerY, scale, r);
  drawHistoryPoints(centerX, centerY, scale, r);
}

function drawLabels(centerX, centerY, scale, r) {
  ctx.fillStyle = "#000";
  ctx.font = "12px sans-serif";
  ctx.textAlign = "center";
  ctx.textBaseline = "top";
  ctx.fillText("-R", centerX - r * scale, centerY + 6);
  ctx.fillText("-R/2", centerX - (r / 2) * scale, centerY + 6);
  ctx.fillText("R/2", centerX + (r / 2) * scale, centerY + 6);
  ctx.fillText("R", centerX + r * scale, centerY + 6);

  ctx.textAlign = "left";
  ctx.textBaseline = "middle";
  ctx.fillText("R", centerX + 6, centerY - r * scale);
  ctx.fillText("R/2", centerX + 6, centerY - (r / 2) * scale);
  ctx.fillText("-R/2", centerX + 6, centerY + (r / 2) * scale);
  ctx.fillText("-R", centerX + 6, centerY + r * scale);
}

function drawHistoryPoints(centerX, centerY, scale, r) {
  for (var i = 0; i < historyEntries.length; i++) {
    var entry = historyEntries[i];
    if (Number(String(entry.r).trim().replace(",", ".")) !== r) continue;
    var x = Number(String(entry.x).trim().replace(",", "."));
    var y = Number(String(entry.y).trim().replace(",", "."));
    if (!Number.isFinite(x) || !Number.isFinite(y)) continue;

    ctx.fillStyle = entry.hit ? "#1a7a1a" : "#c0392b";
    ctx.beginPath();
    ctx.arc(
      centerX + x * scale,
      centerY - y * scale,
      4,
      0,
      Math.PI * 2,
    );
    ctx.fill();
  }
}

function formatServerTime(value) {
  var date = new Date(value);
  if (isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat("ru-RU", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
  }).format(date);
}

function renderRow(entry) {
  var row = document.createElement("tr");
  var values = [
    entry.x,
    entry.y,
    entry.r,
    entry.hit ? "Попадание" : "Промах",
    formatServerTime(entry.serverTime),
    (Number(entry.executionTimeNs) / 1000000).toFixed(3) + " мс",
  ];

  for (var i = 0; i < values.length; i++) {
    var cell = document.createElement("td");
    cell.textContent = values[i];
    if (i === 3) cell.className = entry.hit ? "hit" : "miss";
    row.appendChild(cell);
  }
  resultsBody.appendChild(row);
}

function renderAll(entries) {
  historyEntries = Array.isArray(entries) ? entries : [];
  resultsBody.innerHTML = "";
  for (var i = 0; i < historyEntries.length; i++) {
    renderRow(historyEntries[i]);
  }
  drawGraph();
}

function setStatus(message, isError) {
  requestStatus.textContent = message;
  requestStatus.className = isError ? "error" : "";
}

function parseResponse(response) {
  return response.json().catch(function () {
    throw new Error("Сервер вернул некорректный JSON");
  }).then(function (data) {
    if (!response.ok || data.status !== "ok") {
      throw new Error(data.message || "Ошибка сервера");
    }
    return data;
  });
}

function loadHistory() {
  requestPending = true;
  validateAll(false);
  fetch(API_URL + "?history=1", {
    method: "GET",
    headers: { Accept: "application/json" },
    cache: "no-store",
  })
    .then(parseResponse)
    .then(function (data) {
      renderAll(data.history);
      setStatus("", false);
    })
    .catch(function (error) {
      setStatus("Не удалось загрузить историю: " + error.message, true);
    })
    .finally(function () {
      requestPending = false;
      validateAll(false);
    });
}

submitBtn.addEventListener("click", function () {
  var values = validateAll(true);
  if (requestPending || !values.ok) return;

  requestPending = true;
  submitBtn.disabled = true;
  setStatus("Отправка запроса...", false);

  var params = new URLSearchParams({
    x: values.x,
    r: values.r,
  });
  values.y.forEach(function (y) {
    params.append("y", y);
  });

  fetch(API_URL + "?" + params.toString(), {
    method: "GET",
    headers: { Accept: "application/json" },
    cache: "no-store",
  })
    .then(parseResponse)
    .then(function (data) {
      renderAll(data.history);
      setStatus("Результат получен", false);
    })
    .catch(function (error) {
      setStatus(error.message, true);
    })
    .finally(function () {
      requestPending = false;
      validateAll(false);
    });
});

drawGraph();
validateAll(false);
loadHistory();
