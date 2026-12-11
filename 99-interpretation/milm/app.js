"use strict";

const names = {
  agency: "Agency", event: "Event", year: "Fiscal year",
  commodity: "NIGP code", class: "NIGP class", party: "Party ID"
};
const $ = id => document.getElementById(id);
const query = $("query");
const money = new Intl.NumberFormat("en-US", { style: "currency", currency: "USD" });
const formatEvent = value => value.replaceAll("_", " ").toLowerCase()
  .replace(/^[a-z]/, first => first.toUpperCase());
const display = (dimension, value) => dimension === "event" ? formatEvent(value) : value;
let bindings = restoreContext(window.location.hash);
let acceptedQuestion = "";
let history = [];
let revision = 0;
let timer;
let interpretationTimer;
let pending;
let languageRequest;
let pivotRequest;
let pivotTrigger;
let nextCandidate;
const exploredQuestions = new Set();
const discoveryTrail = [];
let activeDiscovery;
let lastTotal;
let trailTopic = { id: 0, title: "Initial exploration" };

function element(tag, text, className) {
  const node = document.createElement(tag);
  if (text !== undefined) node.textContent = text;
  if (className) node.className = className;
  return node;
}

function change(next, question = acceptedQuestion, inspect = false, newTopic = false) {
  leaveDiscovery();
  if (bindings.event !== next.event || newTopic) rememberTotal();
  if (newTopic) beginTrailTopic(question);
  clearInterpretation();
  history.push({ bindings, question: acceptedQuestion });
  bindings = next;
  resetCopiedContext();
  acceptedQuestion = question;
  query.value = "";
  request(inspect, Boolean(next.event));
  if (!next.event) query.focus();
}

function renderContext() {
  $("bindings").replaceChildren();
  for (const [dimension, value] of Object.entries(bindings)) {
    const chip = element("button", `${names[dimension]}: ${display(dimension, value)} ×`, "chip");
    chip.setAttribute("aria-label", `Remove ${names[dimension]} ${display(dimension, value)}`);
    chip.addEventListener("click", () => {
      const next = { ...bindings };
      delete next[dimension];
      change(next);
    });
    $("bindings").append(chip);
  }
  if (!Object.keys(bindings).length) $("bindings").append(element("span", "Choose a label to narrow the scope."));
  $("copy-context").disabled = !Object.keys(bindings).length;
  $("undo").disabled = !history.length;
  $("reset").disabled = !Object.keys(bindings).length;
  $("evidence-button").disabled = true;
}

function closePivot(restoreFocus = false) {
  pivotRequest?.abort();
  $("label-pivot").hidden = true;
  if (restoreFocus) pivotTrigger?.focus();
}

async function openPivot(dimension, trigger) {
  closePivot();
  pivotTrigger = trigger;
  const controller = new AbortController();
  pivotRequest = controller;
  const next = { ...bindings };
  const selected = next[dimension];
  delete next[dimension];
  const options = $("label-pivot-options");
  $("label-pivot-title").textContent = `Change ${names[dimension].toLowerCase()}`;
  $("label-pivot").hidden = false;
  $("label-pivot-title").focus();
  options.replaceChildren(element("p", "Loading alternatives…"));
  try {
    const response = await fetch(`/api/session?${new URLSearchParams(next)}`, { signal: controller.signal });
    if (!response.ok) throw new Error(await response.text());
    const data = await response.json();
    if (controller.signal.aborted) return;
    const alternatives = (data.groups.find(group => group.dimension === dimension)?.labels ?? [])
      .filter(choice => choice.value !== selected);
    options.replaceChildren();
    if (!alternatives.length) {
      options.append(element("p", "There are no other values with the rest of this context."));
    }
    for (const choice of alternatives) {
      const button = element("button", undefined, "year-option");
      button.append(element("span", display(dimension, choice.value)), element("strong", money.format(choice.amount)));
      button.addEventListener("click", () => change({ ...next, [dimension]: choice.value }));
      options.append(button);
    }
    const remove = element("button", `Remove ${names[dimension].toLowerCase()} filter`);
    remove.addEventListener("click", () => change(next));
    options.append(remove);
  } catch (error) {
    if (!controller.signal.aborted) options.replaceChildren(element("p", error.message));
  }
}

function renderResult(data) {
  const event = bindings.event && data.metrics.find(metric => metric.event === bindings.event);
  $("result").hidden = !event && !activeDiscovery;
  $("metrics-panel").hidden = Boolean(event);
  $("result-evidence").disabled = !event;
  if (!event) return false;
  if (!activeDiscovery && (!lastTotal || lastTotal.topic !== trailTopic ||
      ["event", "year", "agency", "party", "class", "commodity"].some(key => lastTotal.scope[key] !== bindings[key]))) {
    lastTotal = {
      question: acceptedQuestion || `${formatEvent(event.event)} total`,
      topic: trailTopic,
      scope: { ...bindings }, support: data.count,
      rows: [{ label: `${formatEvent(event.event)} total`, amount: event.amount }]
    };
  }

  const years = data.groups.find(group => group.dimension === "year")?.labels ?? [];
  const period = bindings.year ? `FY${bindings.year}` : "FY2036–FY2037";
  $("result-question").hidden = !acceptedQuestion;
  $("result-question").textContent = acceptedQuestion;
  $("result-title").textContent = `${formatEvent(event.event)} total`;
  $("result-value").textContent = money.format(event.amount);
  $("result-evidence").setAttribute("aria-label", `See supporting rows for ${money.format(event.amount)}`);
  $("result-labels").replaceChildren(...Object.entries(names).flatMap(([dimension, name]) => {
    const value = bindings[dimension];
    if (!value) return [];
    const button = element("button", undefined, "result-label");
    button.append(element("span", name, "result-label-name"),
      element("strong", display(dimension, value)), element("span", "›", "year-arrow"));
    button.setAttribute("aria-label", `Change ${name}: ${display(dimension, value)}`);
    button.addEventListener("click", () => openPivot(dimension, button));
    return [button];
  }));
  $("result-scope").textContent =
    `Synthetic CCP fixture · ${period} · Debit-side amounts in USD${bindings.agency ? ` · ${bindings.agency}` : ""}`;
  $("result-years").hidden = years.length < 2;
  $("year-options").replaceChildren(...[...years].sort((a, b) => a.value.localeCompare(b.value)).map(label => {
    const button = element("button", undefined, "year-option");
    const arrow = element("span", "›", "year-arrow");
    arrow.setAttribute("aria-hidden", "true");
    button.append(element("span", `FY${label.value}`), element("strong", money.format(label.amount)), arrow);
    button.setAttribute("aria-label", `Explore fiscal year ${label.value}, ${money.format(label.amount)}`);
    button.addEventListener("click", () => change({ ...bindings, year: label.value }));
    return button;
  }));
  return years.length >= 2;
}

function residualFailureExplanation(next) {
  const driver = next.driver;
  const explanation = element("div", undefined, "residual-failure-explanation");
  const scope = Object.entries(bindings).map(([dimension, value]) =>
    `${names[dimension]}: ${display(dimension, value)}`).join(" · ");
  const ratio = Number(driver.median) > 0 ? Number(driver.tupleAmount) / Number(driver.median) : null;
  const difference = ratio >= 1.5 ? ` (${ratio.toFixed(1)}× the median)` : "";
  explanation.append(
    element("h4", "Why this is suggested", "score-heading"),
    element("p",
      `This ${names[next.dimension].toLowerCase()} contributes ${money.format(next.amount)} to the current total. Its strongest tuple was ${money.format(driver.tupleAmount)} against a ${money.format(driver.median)} median for the same event, agency, and commodity class${difference}.`,
      "score-reason"),
    element("h4", "Labels in scope", "score-heading"),
    element("p", scope, "score-reason"),
    element("p", "These labels filter the candidates. Residual-failure scoring ranks the remaining choices by their highest-scoring tuple.", "score-reason"),
    element("h4", "Residual-failure score breakdown", "score-heading")
  );

  const factors = element("dl", undefined, "score-factors");
  for (const [name, value] of [
    ["Difference from median", money.format(driver.distance)],
    ["+ Accounting residual", money.format(driver.residual)],
    ["× Rarity multiplier", `${driver.rarityMultiplier}×`],
    ["= Residual-failure score", money.format(next.score)]
  ]) {
    factors.append(element("dt", name), element("dd", value));
  }
  explanation.append(factors);
  return explanation;
}

function renderNext(data, show) {
  const next = show && data.groups
    .filter(group => group.labels.length > 1)
    .flatMap(group => group.labels)
    .filter(label => label.driver && Number(label.score) > 0 && label.count < data.count)
    .sort((a, b) => Number(b.score) - Number(a.score))[0];
  $("next-discovery").hidden = !next;
  $("next-choice").replaceChildren();
  if (!next) return null;

  const button = element("button", undefined, "next-candidate");
  button.append(
    element("strong", `Explore ${names[next.dimension].toLowerCase()}: ${display(next.dimension, next.value)} ›`),
    element("span", `${money.format(next.amount)} in this slice · ${next.count.toLocaleString()} tuples`),
    element("span", `Residual-failure score ${money.format(next.score)}`)
  );
  button.addEventListener("click", () => change({ ...bindings, [next.dimension]: next.value }));
  $("next-choice").append(
    button,
    residualFailureExplanation(next),
    element("p", "Select it to narrow the total, then open the supporting rows to inspect what contributed.", "score-reason")
  );
  return next;
}

function scopeText(scope) {
  return Object.entries(scope).map(([key, value]) => `${names[key]}: ${display(key, value)}`).join(" · ");
}

function renderRecordedAnswer(entry, target, focusable) {
  const heading = element(focusable ? "h2" : "h3", entry.question);
  if (focusable) heading.tabIndex = -1;
  target.append(heading, element("p", scopeText(entry.scope), "result-scope"));
  if (entry.support !== undefined) {
    target.append(element("p",
      `${entry.support.toLocaleString()} supporting ${entry.kind === "Trace evidence" ? "relationships" : "tuples"}`, "result-scope"));
  }
  if (entry.rows.length) {
    const amounts = element("dl", undefined, "score-factors");
    for (const row of entry.rows) {
      amounts.append(element("dt", row.label), element("dd", money.format(row.amount)));
    }
    target.append(amounts);
  }
  if (entry.evidence) {
    const evidence = element("details", undefined, "recorded-evidence");
    evidence.append(element("summary", `Supporting rows · ${entry.evidence.rows.length} shown`));
    evidence.append(element("p", `${money.format(entry.evidence.total)} across all matching rows.
      ${entry.evidence.ties ? "Matches the selected tuple total." : "Does not match the selected tuple total."}`));
    const records = element("ul");
    for (const row of entry.evidence.rows) {
      records.append(element("li",
        `${money.format(row.amount)} · FY${row.year} · ${row.party} · partition ${row.partition}, record ${row.record}`));
    }
    evidence.append(records);
    evidence.open = focusable;
    target.append(evidence);
  }
  return heading;
}

function beginTrailTopic(title) {
  trailTopic = { id: trailTopic.id + 1, title };
  renderTrail(true);
}

function renderTrail(collapseEarlier = false) {
  $("discovery-trail").hidden = !discoveryTrail.length;
  const container = $("trail-entries");
  const openGroups = new Set(Array.from(container.querySelectorAll(".trail-topic[open]"), group => group.dataset.topic));
  const existingGroups = new Set(Array.from(container.querySelectorAll(".trail-topic"), group => group.dataset.topic));
  const openSteps = new Set(Array.from(container.querySelectorAll(".trail-step[open]"), step => step.parentElement.id));
  const groups = new Map();
  discoveryTrail.forEach((entry, index) => {
    const item = element("li");
    item.id = `discovery-step-${index + 1}`;
    const details = element("details", undefined, "trail-step");
    details.open = openSteps.has(item.id);
    details.append(element("summary", `Step ${index + 1} · ${entry.question}`));
    renderRecordedAnswer(entry, details, false);
    const copy = element("button", "Copy context", "copy-step");
    copy.type = "button";
    copy.setAttribute("aria-label", `Copy context from step ${index + 1}`);
    const status = element("p", undefined, "copy-status");
    status.setAttribute("role", "status");
    status.hidden = true;
    copy.addEventListener("click", async () => {
      const url = contextUrl(entry.scope);
      status.hidden = false;
      status.replaceChildren();
      try {
        await navigator.clipboard.writeText(url.href);
        status.textContent = "Step context link copied.";
      } catch {
        const link = element("a", "Open this step's context");
        link.href = url.href;
        link.target = "_blank";
        link.rel = "noopener";
        status.append(link);
      }
    });
    details.append(copy, status);
    item.append(details);
    const topic = entry.topic ?? trailTopic;
    if (!groups.has(topic.id)) groups.set(topic.id, { topic, items: [] });
    groups.get(topic.id).items.push(item);
  });
  container.replaceChildren(...Array.from(groups.values(), ({ topic, items }) => {
    const group = element("details", undefined, "trail-topic");
    const id = String(topic.id);
    group.dataset.topic = id;
    group.open = collapseEarlier ? topic.id === trailTopic.id
      : existingGroups.has(id) ? openGroups.has(id) : topic.id === trailTopic.id;
    const list = element("ol", undefined, "trail-topic-steps");
    list.append(...items);
    group.append(element("summary", `${topic.title} · ${items.length} ${items.length === 1 ? "step" : "steps"}`), list);
    return group;
  }));
}

function leaveDiscovery() {
  if (!activeDiscovery) return;
  discoveryTrail.push(activeDiscovery);
  activeDiscovery = undefined;
  renderTrail();
}

function rememberTotal() {
  if (!activeDiscovery && lastTotal &&
      Object.keys(names).every(key => lastTotal.scope[key] === bindings[key]) &&
      !discoveryTrail.includes(lastTotal)) {
    discoveryTrail.push(lastTotal);
    renderTrail();
  }
}

function trailContext() {
  const records = activeDiscovery ? [...discoveryTrail, activeDiscovery] : discoveryTrail;
  const entries = records.map((entry, index) => ({
    id: index + 1, scope: entry.scope, kind: entry.kind, dimension: entry.dimension
  }));
  if (entries.length <= 8) return entries;
  return [entries[0], ...entries.slice(-7)];
}

function historyReferences(target, ids) {
  const links = [];
  for (const id of ids) {
    const entry = discoveryTrail[id - 1] ?? (id === discoveryTrail.length + 1 ? activeDiscovery : undefined);
    if (!entry) continue;
    const link = element("a", `Step ${id}: ${entry.question}`);
    link.href = `#discovery-step-${id}`;
    link.addEventListener("click", event => {
      event.preventDefault();
      const item = $(`discovery-step-${id}`);
      if (!item) {
        $("active-discovery").scrollIntoView({ block: "start" });
        return;
      }
      $("trail-panel").open = true;
      item.closest(".trail-topic").open = true;
      const details = item.querySelector("details");
      details.open = true;
      item.scrollIntoView({ block: "start" });
      details.querySelector("summary").focus({ preventScroll: true });
    });
    links.push(link);
  }
  target.replaceChildren(...(links.length ? [element("strong", "Discovery history used"), ...links] : []));
}

function startDiscovery(question, scope, originalQuestion, newTopic = false) {
  const sameScope = Object.keys(names).every(key => scope[key] === bindings[key]);
  if (!activeDiscovery && lastTotal && sameScope &&
      !discoveryTrail.includes(lastTotal)) discoveryTrail.push(lastTotal);
  leaveDiscovery();
  if (newTopic) beginTrailTopic(originalQuestion);
  if (!sameScope) {
    history.push({ bindings, question: acceptedQuestion });
    bindings = { ...scope };
    resetCopiedContext();
  }
  clearInterpretation();
  acceptedQuestion = originalQuestion;
  query.value = "";
  activeDiscovery = { ...question, scope: { ...scope }, topic: trailTopic };
  exploredQuestions.add(questionKey(question, scope));
  renderTrail();
  renderMode(null, true);
  request(question.kind === "Trace evidence" ? "largest" : false, true);
}

function renderMode(data, focus, inspect = false) {
  $("result-mode").textContent = activeDiscovery ? "Discovery" : "Drilldown";
  $("return-drilldown").hidden = !activeDiscovery;
  $("result-overview").hidden = Boolean(activeDiscovery);
  const content = $("active-discovery");
  content.hidden = !activeDiscovery;
  content.replaceChildren();
  if (!activeDiscovery) return;

  if (data && inspect && activeDiscovery.kind === "Trace evidence") {
    activeDiscovery.evidence = { rows: data.evidence, total: data.detailTotal, ties: data.ties };
  }
  const heading = renderRecordedAnswer(activeDiscovery, content, true);
  if (activeDiscovery.kind === "Trace evidence" && !activeDiscovery.evidence) {
    content.append(element("p", "Loading supporting relationships…", "result-scope"));
  }
  if (focus) {
    heading.focus({ preventScroll: true });
    $("result").scrollIntoView({ block: "start" });
  }
}

function questionKey(question, scope) {
  return JSON.stringify([question.kind, question.dimension, Object.entries(scope).sort()]);
}

function questionButtons(container, questions, scope, originalQuestion = acceptedQuestion, newTopic = false) {
  container.replaceChildren();
  if (!questions?.length) return;
  const heading = element("h3", "Questions to explore", "question-heading");
  const list = element("div", undefined, "guided-list");


  container.append(heading, list);

  const relevance = question => ["Trace evidence", "Change reference group"].includes(question.kind) ? 1 : 0;
  const ranked = () => [...questions].sort((a, b) =>
    Number(exploredQuestions.has(questionKey(a, scope))) - Number(exploredQuestions.has(questionKey(b, scope))) ||
    relevance(b) - relevance(a) || b.support - a.support);

  function renderList() {
    list.replaceChildren();
    for (const question of ranked()) {
      const button = element("button", undefined, "next-candidate");
      const visited = exploredQuestions.has(questionKey(question, scope));
      button.append(element("strong", question.question),
        element("span", `${question.kind} · ${visited ? "Explored" : "New in this session"}`),
        element("span", question.reason));
      button.addEventListener("click", () => {
        startDiscovery(question, scope, originalQuestion, newTopic);
      });
      list.append(button);
    }
  }
  renderList();
}

function renderRelated(data) {
  const related = data.related ?? [];
  $("related-discovery").hidden = !related.length;
  $("related-choices").replaceChildren(...related.map(choice => {
    const button = element("button", undefined, "year-option");
    const label = choice.dimension === "year"
      ? `Same party · FY${choice.value}`
      : `Same party · ${display(choice.dimension, choice.value)}`;
    button.append(element("span", label), element("strong", money.format(choice.amount)));
    button.addEventListener("click", () => change({ ...bindings, [choice.dimension]: choice.value }));
    return button;
  }));
}

function render(data, text, inspect, focusResult) {
  $("partition-count").textContent = `· ${data.partitionCount} IPID partitions`;
  $("discovery-title").textContent = text ? "Matching labels" : "Explore the data";
  $("discovery-description").textContent = text
    ? "These suggestions match what you typed. Choose one to add it to your context."
    : "Choose a label to narrow your view. Suggestions within each dimension are residual-failure-ranked.";
  $("status").textContent = `${data.count.toLocaleString()} tuples in scope`;
  const hasYearBreakdown = renderResult(data);
  renderMode(data, focusResult, inspect);
  if (activeDiscovery) $("result-years").hidden = true;
  const next = renderNext(data, !text && !activeDiscovery && !hasYearBreakdown && !$("result").hidden);
  nextCandidate = next;
  renderRelated(data);
  const remaining = (data.questions ?? []).filter(question =>
    !activeDiscovery || !exploredQuestions.has(questionKey(question, bindings)));
  questionButtons($("guided-questions"), text ? [] : remaining, bindings);
  $("groups").replaceChildren();
  $("other-groups").replaceChildren();
  $("other-dimensions").open = false;

  for (const group of data.groups.filter(group => group.labels.length)) {
    if (!text && hasYearBreakdown && group.dimension === "year") continue;
    const section = element("section", undefined, "group");
    section.append(element("h3", names[group.dimension]));
    for (const label of group.labels) {
      if (label === next) continue;
      const card = element("button", undefined, "candidate");
      card.append(element("strong", display(label.dimension, label.value)));
      card.append(element("small", `${money.format(label.amount)} · ${label.count.toLocaleString()} tuples`));
      if (label.driver) {
        card.append(element("small", `Residual-failure score ${money.format(label.score)}`, "residual-failure-score"));
      }
      card.addEventListener("click", () => change({ ...bindings, [label.dimension]: label.value }));
      section.append(card);
    }
    const secondary = !text && group.labels.length === 1;
    $(secondary ? "other-groups" : "groups").append(section);
  }
  $("other-dimensions").hidden = !$("other-groups").children.length;
  if (!$("groups").children.length && $("other-dimensions").hidden) {
    $("groups").append(element("p", text ? "No matching labels in this context." : "No further labels in this context.", "empty"));
  }
  if (!$("groups").children.length) $("groups").hidden = true;
  else $("groups").hidden = false;

  $("metrics").replaceChildren(...data.metrics.map(metric => {
    const row = element("button", undefined, "metric");
    const name = formatEvent(metric.event);
    const total = money.format(metric.amount);
    const arrow = element("span", "›", "year-arrow");
    arrow.setAttribute("aria-hidden", "true");
    row.type = "button";
    row.setAttribute("aria-label", `Explore ${name}, ${total}`);
    row.append(element("span", name), element("strong", total), arrow);
    row.addEventListener("click", () => change({ ...bindings, event: metric.event }, ""));
    return row;
  }));
  $("evidence-button").disabled = !data.count || !Object.keys(bindings).length;
  if (inspect && !activeDiscovery) {
    if (lastTotal && Object.keys(names).every(key => lastTotal.scope[key] === bindings[key])) {
      lastTotal.evidence = { rows: data.evidence, total: data.detailTotal, ties: data.ties };
    }
    renderEvidence(data);
  }
  else if (focusResult && !activeDiscovery && !$("result").hidden) $("result-title").focus();
}

function renderEvidence(data) {
  const note = data.evidenceCount
    ? `Showing ${data.evidence.length} of ${data.evidenceCount.toLocaleString()} contributing relationships. Total ${money.format(data.detailTotal)}. ${data.ties ? "Matches the selected tuple total." : "Does not match the selected tuple total."}`
    : "No retained relationship rows matched this context.";
  $("evidence-summary").textContent = note;
  $("evidence-rows").replaceChildren(...data.evidence.map(row => {
    const tr = element("tr");
    tr.append(element("td", money.format(row.amount), "row-amount"));
    tr.append(element("td", `FY${row.year}`));
    const party = element("td");
    const partyButton = element("button", row.party, "row-party");
    partyButton.setAttribute("aria-label", `Explore party ${row.party}`);
    partyButton.disabled = bindings.party === row.party;
    partyButton.addEventListener("click", () => change({ ...bindings, party: row.party }));
    party.append(partyButton);
    const detailsCell = element("td");
    const details = element("details", undefined, "row-details");
    details.append(element("summary", `Partition ${row.partition} · record ${row.record}`));
    const fields = element("dl");
    for (const [name, value] of [
      ["Event", formatEvent(row.event)], ["Agency", row.agency], ["Commodity", row.commodity],
      ["Fund", row.fund], ["Contract", row.contract], ["Source rows", row.sourceRows]
    ]) {
      fields.append(element("dt", name), element("dd", value || "—"));
    }
    details.append(fields);
    detailsCell.append(details);
    tr.append(party, detailsCell);
    return tr;
  }));
  $("evidence").hidden = false;
  $("evidence-title").focus();
}

function labelPrefix(data, text) {
  const normalize = value => value.toLowerCase().replaceAll("_", " ").replace(/\s+/g, " ").trim();
  const input = normalize(text);
  const groups = data.groups.map(group => ({
    ...group, labels: group.labels.filter(label => normalize(label.value).startsWith(input))
  }));
  return { ...data, groups };
}

async function request(inspect = false, focusResult = false, immediate = false) {
  closePivot();
  clearTimeout(timer);
  clearTimeout(interpretationTimer);
  pending?.abort();
  pending = new AbortController();
  const version = ++revision;
  const text = query.value.trim();
  const params = new URLSearchParams(bindings);
  if (text) params.set("q", text);
  if (inspect) params.set("evidence", inspect === "largest" ? "largest" : "1");
  if (!inspect || activeDiscovery) $("evidence").hidden = true;
  renderContext();
  $("groups").replaceChildren();
  $("metrics").replaceChildren();
  $("status").textContent = "Updating discovery…";
  try {
    const response = await fetch(`/api/session?${params}`, { signal: pending.signal });
    if (!response.ok) throw new Error(await response.text());
    const data = await response.json();
    if (version !== revision) return;
    const matches = text ? labelPrefix(data, text) : data;
    if (!text || inspect || matches.groups.some(group => group.labels.length)) {
      render(matches, text, inspect, focusResult);
      return;
    }
    render(data, "", false, false);
    $("groups").hidden = true;
    $("other-dimensions").hidden = true;
    if (immediate || text.length >= 3) {
      $("discovery-title").textContent = "Question";
      $("discovery-description").textContent = "Checking how this fits the available data.";
      if (immediate) ask();
      else interpretationTimer = setTimeout(ask, 950);
    } else {
      $("discovery-title").textContent = "Explore the data";
      $("discovery-description").textContent = "Keep typing or press Enter.";
    }
  } catch (error) {
    if (version === revision && error.name !== "AbortError") {
      $("status").textContent = `Unable to update the session. ${error.message}`;
    }
  }
}

query.addEventListener("input", () => {
  clearInterpretation();
  clearTimeout(timer);
  pending?.abort();
  revision++;
  $("groups").replaceChildren();
  $("evidence").hidden = true;
  timer = setTimeout(request, 140);
});
$("search-form").addEventListener("submit", event => { event.preventDefault(); request(false, false, true); });
$("undo").addEventListener("click", () => {
  clearInterpretation();
  leaveDiscovery();
  const previous = history.pop();
  bindings = previous.bindings;
  resetCopiedContext();
  acceptedQuestion = previous.question;
  query.value = "";
  request();
  query.focus();
});
$("copy-context").addEventListener("click", copyContext);
$("reset").addEventListener("click", () => change({}, ""));
$("evidence-button").addEventListener("click", () => request(true));
$("result-evidence").addEventListener("click", () => request(true));
$("return-drilldown").addEventListener("click", () => {
  leaveDiscovery();
  request(false, true);
});
$("close-label-pivot").addEventListener("click", () => closePivot(true));
$("evidence-follow-up").addEventListener("click", () => query.focus());
$("ask-next").addEventListener("click", () => {
  clearInterpretation();
  ask(nextCandidate, nextCandidate
    ? "Explain why the suggested label is worth following and give a related next step beyond selecting it."
    : `What new, related activity can I explore from my current selection? Do not suggest selecting its existing labels again.${
      activeDiscovery ? ` I just investigated ${activeDiscovery.question}` : ""}`);
});
request();

function clearInterpretation() {
  clearTimeout(interpretationTimer);
  languageRequest?.abort();
  $("interpretation").hidden = true;
  $("next-description").hidden = true;
  $("ask").disabled = false;
  $("ask-next").disabled = false;
  $("ask-next").textContent = "Ask MILM what to explore next";
}

async function ask(suggestion = null, followUp = "") {
  const text = followUp || query.value.trim();
  if (!text || (languageRequest && !languageRequest.signal.aborted)) return;
  if (!followUp) rememberTotal();
  clearInterpretation();
  const controller = new AbortController();
  languageRequest = controller;
  const panel = $(followUp ? "next-description" : "interpretation");
  const content = $(followUp ? "next-description-text" : "interpretation-text");
  const choices = $(followUp ? "next-description-choices" : "interpretation-choices");
  const references = $(followUp ? "next-description-history" : "interpretation-history");
  references.replaceChildren();
  const button = $(followUp ? "ask-next" : "ask");
  button.disabled = true;
  if (followUp) button.textContent = "Thinking…";
  panel.hidden = false;
  content.textContent = "Thinking…";
  choices.replaceChildren();
  $(followUp ? "next-description-questions" : "interpretation-questions").replaceChildren();
  try {
    const response = await fetch("/api/language", {
      method: "POST",
      headers: { "X-MILM-Request": "interpret" },
      body: new URLSearchParams({
        ...bindings, q: text, trail: JSON.stringify(trailContext()),
        ...(followUp ? { followUp: "1" } : {}),
        ...(suggestion ? { suggestedDimension: suggestion.dimension, suggestedValue: suggestion.value } : {})
      }),
      signal: controller.signal
    });
    if (!response.ok) throw new Error(await response.text());
    const result = await response.json();
    if (controller.signal.aborted) return;
    content.textContent = result.explanation;
    historyReferences(references, result.usedHistory ?? []);
    questionButtons($(followUp ? "next-description-questions" : "interpretation-questions"),
      result.questions, result.questionScope ?? bindings, followUp ? acceptedQuestion : text, !followUp);
    for (const selection of result.choices) {
      const label = Object.entries(selection).map(([dimension, value]) =>
        value === "__clear__" ? `Clear ${names[dimension].toLowerCase()}`
          : `${names[dimension]}: ${display(dimension, value)}`).join(" · ");
      const button = element("button", result.choices.length === 1 ? "Apply context" : label);
      button.addEventListener("click", () => {
        const next = Object.fromEntries(Object.entries({ ...bindings, ...selection })
          .filter(([, value]) => value !== "__clear__"));
        change(next, followUp ? acceptedQuestion : text, false, !followUp);
      });
      choices.append(button);
      if (result.choices.length === 1) {
        content.append(document.createTextNode(` Proposed context: ${label}.`));
      }
    }
  } catch (error) {
    if (!controller.signal.aborted) {
      content.textContent = error.message;
      languageRequest = undefined;
    }
  } finally {
    if (!controller.signal.aborted) {
      button.disabled = false;
      if (followUp) button.textContent = "Ask MILM what to explore next";
    }
  }
}

function restoreContext(hash) {
  if (!hash.startsWith("#context=")) return {};
  const values = new URLSearchParams(hash.slice("#context=".length));
  return Object.fromEntries(Object.keys(names).flatMap(dimension => {
    const value = values.get(dimension);
    return value && value.length <= 256 ? [[dimension, value]] : [];
  }));
}

function resetCopiedContext() {
  $("copy-status").hidden = true;
  if (window.location.hash.startsWith("#context=")) {
    window.history.replaceState(null, "", window.location.pathname + window.location.search);
  }
}

function contextUrl(scope) {
  const url = new URL(window.location.href);
  url.hash = `context=${new URLSearchParams(scope)}`;
  return url;
}

async function copyContext() {
  const url = contextUrl(bindings);
  window.history.replaceState(null, "", url);
  const result = $("copy-status");
  result.hidden = false;
  try {
    await navigator.clipboard.writeText(url.href);
    result.textContent = "Context link copied. Open it or refresh this page to restore the selections.";
  } catch {
    result.textContent = "Context saved in the address bar. Copy the address or refresh to restore the selections.";
  }
}
