(() => {
  "use strict";

  const BILLER_META = {
    ELECTRO_CO: {
      code: "ELECTRO_CO",
      label: "ElectroCo",
      serviceId: "11111111-1111-1111-1111-111111111101",
      fieldKey: "meterNumber",
      fieldLabel: "Meter Number (ElectroCo)",
      placeholder: "e.g. 12345678",
      defaultRef: "12345678",
      defaultAmount: "350.00",
      supportsInquiry: true,
      presets: [
        { id: "ec_ok", label: "Success (12345678)", ref: "12345678", amount: "350.00", inquire: true, tone: "" },
        { id: "ec_fail", label: "Biller Refusal + Refund (20000000)", ref: "20000000", amount: "150.00", inquire: false, tone: "chip-btn--danger" },
        { id: "ec_timeout", label: "12s Timeout -> UNKNOWN (99999999)", ref: "99999999", amount: "200.00", inquire: false, tone: "chip-btn--warn" }
      ]
    },
    AQUA_CO: {
      code: "AQUA_CO",
      label: "AquaCo",
      serviceId: "11111111-1111-1111-1111-111111111102",
      fieldKey: "subscriptionNumber",
      fieldLabel: "Subscription Number (AquaCo)",
      placeholder: "e.g. W-1001",
      defaultRef: "W-1001",
      defaultAmount: "80.00",
      supportsInquiry: true,
      presets: [
        { id: "aq_ok", label: "Success W-1001 (80 EGP)", ref: "W-1001", amount: "80.00", inquire: false, tone: "" },
        { id: "aq_over", label: "Overpayment Refusal + Refund (150 EGP)", ref: "W-1001", amount: "150.00", inquire: false, tone: "chip-btn--danger" }
      ]
    },
    TOPUP_NET: {
      code: "TOPUP_NET",
      label: "TopUpNet",
      serviceId: "11111111-1111-1111-1111-111111111103",
      fieldKey: "phoneNumber",
      fieldLabel: "Mobile Number (TopUpNet)",
      placeholder: "e.g. 01000000000",
      defaultRef: "01000000000",
      defaultAmount: "100.00",
      supportsInquiry: false,
      presets: [
        { id: "tn_async", label: "Async 202 + Callback (100 EGP)", ref: "01000000000", amount: "100.00", inquire: false, tone: "chip-btn--cobalt" }
      ]
    }
  };

  const state = {
    selectedBiller: "ELECTRO_CO",
    servicesByBiller: {},
    customer: loadStoredCustomer(),
    sessionRole: "NONE",
    csrfToken: null,
    balance: null,
    dailyUsage: null,
    paymentSummary: null,
    feed: [],
    notifications: [],
    activeNotifFilter: "ALL",
    lastPaymentRequest: null,
    lastUnknownRef: null,
    inspectedPayment: null,
    authMode: "LOGIN"
  };

  const $ = (id) => document.getElementById(id);

  function loadStoredCustomer() {
    try {
      const raw = sessionStorage.getItem("paylink_demo_customer");
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  }

  function saveStoredCustomer(customer) {
    state.customer = customer;
    try {
      if (customer) {
        sessionStorage.setItem("paylink_demo_customer", JSON.stringify(customer));
      } else {
        sessionStorage.removeItem("paylink_demo_customer");
      }
    } catch {
      // Ignore storage failures in restricted contexts
    }
  }

  function uuid() {
    if (window.crypto && typeof window.crypto.randomUUID === "function") {
      return window.crypto.randomUUID();
    }
    return "id-" + Math.random().toString(36).slice(2) + "-" + Date.now().toString(36);
  }

  function formatMoney(val) {
    const n = Number(val);
    if (Number.isNaN(n)) return "—";
    return n.toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  }

  function escapeHtml(str) {
    return String(str ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  function showToast(message, tone = "ok") {
    const region = $("toastRegion");
    const node = document.createElement("div");
    node.className = `toast toast--${tone}`;
    node.textContent = message;
    region.appendChild(node);
    setTimeout(() => {
      node.remove();
    }, 4200);
  }

  function setFeedback(text, tone = "") {
    const el = $("payFormFeedback");
    el.textContent = text || "";
    el.className = "inline-feedback" + (tone ? ` inline-feedback--${tone}` : "");
  }

  function updateRawConsole(method, path, status, ms, data) {
    $("rawMethodPath").textContent = `${method} ${path}`;
    const statusBadge = $("rawHttpStatus");
    statusBadge.textContent = status ? `HTTP ${status}` : "NETWORK";
    if (status >= 200 && status < 300) {
      statusBadge.className = status === 202 ? "badge badge--amber mono" : "badge badge--emerald mono";
    } else if (status >= 400) {
      statusBadge.className = "badge badge--crimson mono";
    } else {
      statusBadge.className = "badge badge--neutral mono";
    }
    $("rawLatency").textContent = `${Math.round(ms)} ms`;
    $("rawApiOutput").textContent = typeof data === "string" ? data : JSON.stringify(data, null, 2);
  }

  async function refreshCsrf() {
    const res = await fetch("/api/accounts/csrf", { credentials: "same-origin" });
    if (res.ok) {
      const json = await res.json();
      state.csrfToken = json.csrfToken;
      return state.csrfToken;
    }
    return null;
  }

  async function ensureCustomerSession() {
    if (state.sessionRole === "CUSTOMER") {
      return true;
    }
    if (!state.customer || !state.customer.email || !state.customer.password) {
      return false;
    }
    await refreshCsrf();
    const res = await fetch("/api/accounts/login", {
      method: "POST",
      credentials: "same-origin",
      headers: {
        "Content-Type": "application/json",
        "X-CSRF-Token": state.csrfToken || ""
      },
      body: JSON.stringify({
        email: state.customer.email,
        password: state.customer.password
      })
    });
    if (res.ok) {
      const cust = await res.json();
      saveStoredCustomer({ ...cust, password: state.customer.password });
      state.sessionRole = "CUSTOMER";
      await refreshCsrf();
      updateHeaderRolePill();
      return true;
    }
    return false;
  }

  async function ensureSupportSession() {
    if (state.sessionRole === "SUPPORT") {
      return true;
    }
    const username = $("inputSupportUser").value.trim();
    const password = $("inputSupportPass").value;
    if (!username || !password) return false;
    await refreshCsrf();
    const res = await fetch("/api/support/login", {
      method: "POST",
      credentials: "same-origin",
      headers: {
        "Content-Type": "application/json",
        "X-CSRF-Token": state.csrfToken || ""
      },
      body: JSON.stringify({ username, password })
    });
    if (res.ok) {
      state.sessionRole = "SUPPORT";
      await refreshCsrf();
      updateHeaderRolePill();
      $("supportAuthStatus").textContent = `Support: Signed In (${username})`;
      $("supportAuthStatus").className = "badge badge--amber";
      return true;
    }
    return false;
  }

  async function apiFetch(method, path, options = {}) {
    const {
      body = null,
      headers = {},
      includeCsrf = false,
      scope = "NONE",
      logRaw = true,
      _retried = false
    } = options;

    if (scope === "CUSTOMER_SESSION") {
      const ok = await ensureCustomerSession();
      if (!ok) {
        const err = { error: "Customer session required. Click 1-Click Demo Customer or sign in under Tab 3." };
        if (logRaw) updateRawConsole(method, path, 401, 0, err);
        return { ok: false, status: 401, data: err, ms: 0 };
      }
    } else if (scope === "SUPPORT_SESSION") {
      const ok = await ensureSupportSession();
      if (!ok) {
        const err = { error: "Support authentication failed. Check Support credentials in Tab 5." };
        if (logRaw) updateRawConsole(method, path, 401, 0, err);
        return { ok: false, status: 401, data: err, ms: 0 };
      }
    }

    const reqHeaders = { ...headers };
    if (body !== null && !reqHeaders["Content-Type"]) {
      reqHeaders["Content-Type"] = "application/json";
    }
    if (scope === "CUSTOMER_HEADER" && state.customer?.id) {
      reqHeaders["X-Customer-Id"] = String(state.customer.id);
    }
    if (scope === "ADMIN") {
      reqHeaders["X-Admin-Role"] = "ADMIN";
    }
    if (includeCsrf) {
      if (!state.csrfToken) {
        await refreshCsrf();
      }
      reqHeaders["X-CSRF-Token"] = state.csrfToken || "";
    }

    const t0 = performance.now();
    const res = await fetch(path, {
      method,
      credentials: "same-origin",
      headers: reqHeaders,
      body: body !== null ? (typeof body === "string" ? body : JSON.stringify(body)) : undefined
    });
    const ms = performance.now() - t0;

    if (!_retried && (res.status === 401 || res.status === 403) && (scope === "CUSTOMER_SESSION" || scope === "SUPPORT_SESSION")) {
      state.sessionRole = "NONE";
      state.csrfToken = null;
      return apiFetch(method, path, { ...options, _retried: true });
    }

    const text = await res.text();
    let parsed = text;
    try {
      parsed = text ? JSON.parse(text) : { status: res.status, empty: true };
    } catch {
      parsed = text || { status: res.status };
    }

    if (logRaw) {
      updateRawConsole(method, path, res.status, ms, parsed);
    }
    return { ok: res.ok, status: res.status, data: parsed, ms };
  }

  function initialsOf(name) {
    const parts = String(name || "").trim().split(/\s+/).filter(Boolean);
    if (parts.length === 0) return "?";
    if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
    return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
  }

  function updateHeaderRolePill() {
    const pill = $("sessionRolePill");
    if (state.sessionRole === "SUPPORT") {
      pill.textContent = "Support Session Active";
      pill.className = "role-pill sr-only role-pill--support";
    } else if (state.customer) {
      pill.textContent = `Customer #${state.customer.id} (${state.customer.verificationLevel || "BASIC"})`;
      pill.className = "role-pill sr-only role-pill--customer";
    } else {
      pill.textContent = "No Active Session";
      pill.className = "role-pill sr-only";
    }

    const avatar = $("headerUserAvatar");
    const uname = $("headerUserName");
    const usub = $("headerUserSub");
    if (avatar && uname && usub) {
      if (state.customer) {
        avatar.textContent = initialsOf(state.customer.fullName || state.customer.email);
        uname.textContent = state.customer.fullName || state.customer.email;
        usub.textContent = `${state.customer.verificationLevel || "BASIC"} • #${state.customer.id}`;
      } else {
        avatar.textContent = "?";
        uname.textContent = "Sign In / Register";
        usub.textContent = "Guest browsing";
      }
    }
  }

  function updatePipeline(stageState, subtitle, msLabel) {
    const nodes = document.querySelectorAll("#pipelineSteps .pipe-step");
    nodes.forEach((node) => {
      node.classList.remove("is-done", "is-active", "is-warn", "is-fail");
      const step = Number(node.dataset.step);
      if (stageState === "IDLE") return;
      if (stageState === "IN_FLIGHT") {
        if (step <= 2) node.classList.add("is-done");
        else if (step === 3) node.classList.add("is-active");
      } else if (stageState === "REJECTED") {
        if (step === 1) node.classList.add("is-fail");
      } else if (stageState === "COMPLETED") {
        node.classList.add("is-done");
      } else if (stageState === "SENT_TO_BILLER") {
        if (step <= 3) node.classList.add("is-done");
        else if (step === 4) node.classList.add("is-active");
      } else if (stageState === "UNKNOWN") {
        if (step <= 3 || step >= 5) node.classList.add("is-done");
        else if (step === 4) node.classList.add("is-warn");
      } else if (stageState === "REFUNDED" || stageState === "FAILED") {
        if (step <= 3 || step >= 5) node.classList.add("is-done");
        else if (step === 4) node.classList.add("is-fail");
      }
    });
    if (subtitle) $("pipelineSubtitle").textContent = subtitle;
    if (msLabel !== undefined) $("pipelineLatency").textContent = msLabel;
  }

  function statusBadgeClass(status) {
    switch (status) {
      case "COMPLETED":
      case "APPROVED":
      case "MATCHED":
        return "badge badge--emerald";
      case "UNKNOWN":
      case "PENDING_RECONCILIATION":
      case "PENDING":
      case "HOLD":
        return "badge badge--amber";
      case "SENT_TO_BILLER":
      case "CREDIT":
      case "CAPTURE":
        return "badge badge--cobalt";
      case "FAILED":
      case "REFUNDED":
      case "REJECTED":
      case "BLOCKED":
      case "RELEASE":
        return "badge badge--crimson";
      default:
        return "badge badge--neutral";
    }
  }

  function updateKpiCards(lastPayment = null) {
    if (state.balance) {
      $("kpiAvailableBalance").textContent = `${formatMoney(state.balance.availableBalance)} EGP`;
      $("kpiHeldBalance").textContent = `${formatMoney(state.balance.heldBalance)} EGP`;
    } else {
      $("kpiAvailableBalance").textContent = "— EGP";
      $("kpiHeldBalance").textContent = "— EGP";
    }

    if (state.customer) {
      $("kpiCustomerSubtitle").textContent = `${state.customer.fullName} (${state.customer.email})`;
      $("kpiWalletSubtitle").textContent = `Wallet #${state.customer.walletId}`;
      $("kpiAccountTier").textContent = state.customer.verificationLevel || "BASIC";
      $("kpiTierTag").textContent = state.customer.verificationLevel === "VERIFIED" ? "KYC OK" : "BASIC";
      $("profCustomerId").textContent = state.customer.id;
      $("profWalletId").textContent = state.customer.walletId;
      $("profTier").textContent = state.customer.verificationLevel || "BASIC";
      if ($("profFullName")) $("profFullName").textContent = state.customer.fullName || "PayLink Customer";
      if ($("profEmail")) $("profEmail").textContent = state.customer.email || "";
      if ($("profAvatar")) $("profAvatar").textContent = initialsOf(state.customer.fullName || state.customer.email);
      if (!$("inputSupportCustomerId").value) {
        $("inputSupportCustomerId").value = state.customer.id;
      }
    } else {
      $("kpiCustomerSubtitle").textContent = "No customer active — click 1-Click Demo or Sign In";
      $("kpiWalletSubtitle").textContent = "Wallet ID: —";
      $("kpiAccountTier").textContent = "—";
      $("kpiTierTag").textContent = "TIER";
      if ($("profFullName")) $("profFullName").textContent = "No Active Customer";
      if ($("profEmail")) $("profEmail").textContent = "Sign in or launch a 1-Click Demo account to manage your profile and wallet ledger.";
      if ($("profAvatar")) $("profAvatar").textContent = "?";
    }

    if (state.dailyUsage) {
      const used = Number(state.dailyUsage.used || 0);
      const limit = Number(state.dailyUsage.limit || 5000);
      $("kpiDailyLimitMeta").textContent = `Daily Used: ${formatMoney(used)} / ${formatMoney(limit)} EGP`;
      $("profLimitLabel").textContent = `${formatMoney(used)} / ${formatMoney(limit)} EGP`;
      const pct = limit > 0 ? Math.min(100, Math.round((used / limit) * 100)) : 0;
      $("profLimitBar").style.width = `${pct}%`;
    } else {
      $("kpiDailyLimitMeta").textContent = "Daily Limit: — / —";
    }

    if (state.paymentSummary) {
      $("profCounts").textContent = `${state.paymentSummary.totalCount || 0} / ${state.paymentSummary.completedCount || 0}`;
    }

    if (lastPayment) {
      $("kpiLastState").textContent = lastPayment.status || lastPayment.code || "DONE";
      $("kpiLastStateTag").textContent = lastPayment.billerCode || "TXN";
      $("kpiLastRefMeta").textContent = lastPayment.paymentReference
        ? `${lastPayment.paymentReference} • ${formatMoney(lastPayment.amount)} EGP`
        : (lastPayment.message || "Check API Trace");
    } else {
      $("kpiLastState").textContent = "READY";
      $("kpiLastStateTag").textContent = "IDLE";
      $("kpiLastRefMeta").textContent = "No recent checkout";
    }
  }

  async function checkHealth() {
    const badge = $("btnHealthBadge");
    const text = $("healthBadgeText");
    try {
      const res = await fetch("/actuator/health");
      const data = await res.json();
      if (res.ok && data.status === "UP") {
        const db = data.components?.db?.status || "UP";
        const mq = data.components?.rabbit?.status || "UP";
        text.textContent = "System UP";
        badge.title = `DB ${db} • RabbitMQ ${mq} (click to refresh)`;
        badge.className = "status-pill status-pill--up";
      } else {
        text.textContent = `System ${data.status || "DEGRADED"}`;
        badge.className = "status-pill status-pill--down";
      }
    } catch {
      text.textContent = "System Unreachable";
      badge.className = "status-pill status-pill--down";
    }
  }

  async function loadCatalogServices() {
    for (const code of Object.keys(BILLER_META)) {
      try {
        const res = await fetch(`/api/billers/${code}/services`);
        if (res.ok) {
          const list = await res.json();
          if (Array.isArray(list) && list.length > 0) {
            state.servicesByBiller[code] = list[0];
          }
        }
      } catch {
        // Fallback to static BILLER_META
      }
    }
  }

  function getSelectedMeta() {
    const base = BILLER_META[state.selectedBiller];
    const svc = state.servicesByBiller[state.selectedBiller];
    return {
      ...base,
      serviceId: svc?.serviceId || base.serviceId,
      fieldKey: svc?.requiredInputField || base.fieldKey
    };
  }

  function selectBiller(code) {
    state.selectedBiller = code;
    const meta = getSelectedMeta();
    document.querySelectorAll(".biller-tile").forEach((el) => {
      el.classList.toggle("is-selected", el.dataset.biller === code);
    });
    $("selectedServiceBadge").textContent = `SERVICE: ${code}`;
    $("labelAccountRef").textContent = meta.fieldLabel;
    $("inputAccountRef").placeholder = meta.placeholder;
    $("inputAccountRef").value = meta.defaultRef;
    $("inputAmount").value = meta.defaultAmount;
    $("billerPresetLabel").textContent = `${meta.label} Test Scenarios`;
    $("btnInquire").disabled = !meta.supportsInquiry;
    $("btnInquire").title = meta.supportsInquiry
      ? "Fetch live due amount from biller"
      : "TopUpNet does not expose bill inquiry (top-up uses chosen amount)";

    renderBillerPresets(meta);
    updateFeeQuote();
    setFeedback("");
  }

  function renderBillerPresets(meta) {
    const container = $("billerPresetButtons");
    container.innerHTML = "";
    meta.presets.forEach((p) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = `chip-btn ${p.tone}`;
      btn.textContent = p.label;
      btn.addEventListener("click", async () => {
        container.querySelectorAll(".chip-btn").forEach((c) => c.classList.remove("is-active"));
        btn.classList.add("is-active");
        $("inputAccountRef").value = p.ref;
        $("inputAmount").value = p.amount;
        await updateFeeQuote();
        if (p.inquire && meta.supportsInquiry) {
          await handleInquire(false);
        } else if (p.ref === "20000000") {
          setFeedback("Loaded ElectroCo meter 20000000: returns HTTP 502 declined -> automatic refund.", "warn");
        } else if (p.ref === "99999999") {
          setFeedback("Loaded ElectroCo meter 99999999: delays 12s -> hits 10s read timeout -> UNKNOWN (held funds).", "warn");
        } else if (codeMatchesAquaOverpay(meta.code, p.amount)) {
          setFeedback("Loaded AquaCo W-1001 overpay 150 EGP (> 100 EGP bill) -> biller refusal -> automatic refund.", "warn");
        } else {
          setFeedback(`Loaded ${p.label} — click Pay Now to execute.`, "ok");
        }
      });
      container.appendChild(btn);
    });
  }

  function codeMatchesAquaOverpay(code, amount) {
    return code === "AQUA_CO" && Number(amount) > 100;
  }

  async function updateFeeQuote() {
    const meta = getSelectedMeta();
    const amount = Number($("inputAmount").value || 0);
    const agent = $("chkAgentMode").checked;
    if (amount <= 0) {
      $("quoteFee").textContent = "0.00 EGP";
      $("quoteTotal").textContent = "0.00 EGP";
      return;
    }
    try {
      const res = await fetch(
        `/api/billers/services/${meta.serviceId}/fee-quote?amount=${encodeURIComponent(amount.toFixed(2))}&agent=${agent}`
      );
      if (res.ok) {
        const q = await res.json();
        $("quoteFee").textContent = `${formatMoney(q.feeAmount)} EGP`;
        $("quoteTotal").textContent = `${formatMoney(q.totalAmount)} EGP`;
        $("quotePromoBadge").classList.toggle("is-hidden", !q.promotionalApplied);
        const showCommission = agent && Number(q.agentCommission) > 0;
        $("quoteAgentBadge").classList.toggle("is-hidden", !showCommission);
        $("quoteCommission").textContent = formatMoney(q.agentCommission);
      }
    } catch {
      // Non-fatal quote preview failure
    }
  }

  async function refreshWalletData() {
    if (!state.customer) {
      updateKpiCards();
      return;
    }
    const ok = await ensureCustomerSession();
    if (!ok) return;

    const [meRes, balRes, histRes, usageRes, sumRes] = await Promise.all([
      apiFetch("GET", "/api/accounts/me", { logRaw: false }),
      apiFetch("GET", "/api/wallet/balance", { logRaw: false }),
      apiFetch("GET", "/api/wallet/history", { logRaw: false }),
      apiFetch("GET", `/api/wallets/${state.customer.walletId}/daily-limit-usage`, { scope: "CUSTOMER_HEADER", logRaw: false }),
      apiFetch("GET", `/api/wallets/${state.customer.walletId}/payments/summary`, { scope: "CUSTOMER_HEADER", logRaw: false })
    ]);

    if (meRes.ok && meRes.data?.id) {
      saveStoredCustomer({ ...meRes.data, password: state.customer.password });
      $("inputSupportCustomerId").value = state.customer.id;
    }
    if (balRes.ok) state.balance = balRes.data;
    if (usageRes.ok && usageRes.data?.data) state.dailyUsage = usageRes.data.data;
    if (sumRes.ok && sumRes.data?.data) state.paymentSummary = sumRes.data.data;
    if (histRes.ok && Array.isArray(histRes.data)) renderLedgerTable(histRes.data);

    updateHeaderRolePill();
    updateKpiCards(state.feed[0] || null);
  }

  async function syncWalletPayments() {
    if (!state.customer) return;
    const res = await apiFetch("GET", `/api/wallets/${state.customer.walletId}/payments`, {
      scope: "CUSTOMER_HEADER",
      logRaw: true
    });
    if (res.ok && Array.isArray(res.data?.payments)) {
      const existingByRef = new Map(state.feed.map((p) => [p.paymentReference, p]));
      res.data.payments.forEach((p) => {
        if (!existingByRef.has(p.paymentReference)) {
          state.feed.push({
            paymentReference: p.paymentReference,
            billerCode: p.billerCode || "BILLER",
            amount: p.amount,
            fee: p.fee,
            status: p.status,
            message: p.message || p.code,
            createdAt: p.createdAt,
            durationMs: 0
          });
        } else {
          Object.assign(existingByRef.get(p.paymentReference), {
            status: p.status,
            message: p.message || p.code
          });
        }
      });
      renderFeed();
      renderRecentRefChips();
    }
  }

  function renderLedgerTable(entries) {
    const tbody = $("ledgerTableBody");
    if (!entries || entries.length === 0) {
      tbody.innerHTML = '<tr><td colspan="5" class="table-empty">No ledger entries recorded yet for this wallet.</td></tr>';
      return;
    }
    tbody.innerHTML = entries
      .slice()
      .reverse()
      .map((row, idx) => {
        const ref = row.reference || "—";
        const refCell = ref.startsWith("PAY-")
          ? `<button type="button" class="link-btn" data-inspect-ref="${escapeHtml(ref)}">${escapeHtml(ref)}</button>`
          : `<span class="mono">${escapeHtml(ref)}</span>`;
        return `
          <tr>
            <td class="mono">${entries.length - idx}</td>
            <td><span class="${statusBadgeClass(row.operationType)}">${escapeHtml(row.operationType)}</span></td>
            <td class="mono">${Number(row.availableDelta) >= 0 ? "+" : ""}${formatMoney(row.availableDelta)}</td>
            <td class="mono">${Number(row.heldDelta) >= 0 ? "+" : ""}${formatMoney(row.heldDelta)}</td>
            <td>${refCell}</td>
          </tr>
        `;
      })
      .join("");

    tbody.querySelectorAll("[data-inspect-ref]").forEach((btn) => {
      btn.addEventListener("click", () => openInspectorForRef(btn.dataset.inspectRef));
    });
  }

  function recordPaymentInFeed(data, billerCode, durationMs) {
    if (!data) return;
    if (data.status === "UNKNOWN" && data.paymentReference) {
      state.lastUnknownRef = data.paymentReference;
    }
    const entry = {
      paymentReference: data.paymentReference || `ERR-${Date.now()}`,
      billerCode,
      amount: data.amount ?? $("inputAmount").value,
      fee: data.fee ?? 0,
      status: data.status || data.code || "ERROR",
      message: data.message || "",
      createdAt: data.createdAt || new Date().toISOString(),
      durationMs
    };
    const existing = state.feed.find((item) => item.paymentReference === entry.paymentReference);
    if (existing) {
      Object.assign(existing, entry);
    } else {
      state.feed.unshift(entry);
    }
    renderFeed();
    renderRecentRefChips();
    updateKpiCards(entry);

    if (data.paymentReference) {
      $("inputInspectRef").value = data.paymentReference;
      if (data.status === "COMPLETED") {
        $("inputRefundPaymentRef").value = data.paymentReference;
      }
    }
  }

  function recordNotification(data, billerCode, options = {}) {
    if (!data) return;
    const status = data.status || (data.code === "ACCOUNT_BLOCKED" ? "FAILED" : "");
    if (!["COMPLETED", "FAILED", "REFUNDED", "UNKNOWN"].includes(status)) return;

    const isGuest = Boolean(options.guest);
    const mobile = options.mobileNumber || "";
    const pushToken = options.pushToken || "";
    const ref = data.paymentReference || "N/A";
    const amt = formatMoney(data.amount ?? $("inputAmount").value);
    const fee = formatMoney(data.fee ?? 0);

    let title = "";
    let body = "";
    let filterType = status;
    if (status === "COMPLETED") {
      title = `Receipt • ${billerCode} Paid`;
      body = `Payment ${ref} for ${amt} EGP (fee ${fee} EGP) confirmed.`;
    } else if (status === "UNKNOWN") {
      title = `Pending Reconciliation • ${billerCode}`;
      body = `Payment ${ref} outcome is UNKNOWN after biller timeout. Funds held pending daily settlement.`;
    } else {
      filterType = "FAILED";
      title = `Payment Declined & Released • ${billerCode}`;
      body = `Payment ${ref} failed (${data.message || data.code}). Held balance has been released.`;
    }

    const channels = [];
    if (mobile) channels.push(`SMS -> ${mobile}`);
    if (isGuest) channels.push("PUSH SKIPPED (FR-14 Guest)");
    else if (pushToken) channels.push(`PUSH -> ${pushToken}`);
    else channels.push("RabbitMQ Log Transport");

    state.notifications.unshift({
      id: uuid(),
      time: new Date().toLocaleTimeString(),
      paymentReference: ref,
      billerCode,
      status,
      filterType,
      guest: isGuest,
      channels,
      title,
      message: body
    });
    $("notifCountBadge").textContent = String(state.notifications.length);
    if ($("activityNotifPillCount")) {
      $("activityNotifPillCount").textContent = String(state.notifications.length);
    }
    renderNotifications();
  }

  function renderFeed() {
    const container = $("livePaymentFeed");
    if (state.feed.length === 0) {
      container.innerHTML = `
        <div class="empty-state">
          <p>No payments yet</p>
          <span>Click <strong>1-Click Demo</strong> or Sign In, then press <strong>Pay Now</strong>.</span>
        </div>`;
      return;
    }

    container.innerHTML = state.feed
      .slice(0, 20)
      .map(
        (item) => `
        <div class="feed-item" data-feed-ref="${escapeHtml(item.paymentReference)}">
          <div class="feed-item-main">
            <div class="feed-item-ref mono">
              <span>${escapeHtml(item.paymentReference)}</span>
              <span class="${statusBadgeClass(item.status)}">${escapeHtml(item.status)}</span>
            </div>
            <div class="feed-item-sub">${escapeHtml(item.billerCode)} • ${escapeHtml(item.message || "Processed")}</div>
          </div>
          <div class="feed-item-right">
            <span class="feed-item-amt mono">${formatMoney(item.amount)} EGP</span>
            <span class="hint-text mono">fee ${formatMoney(item.fee)}${item.durationMs ? ` • ${Math.round(item.durationMs)}ms` : ""}</span>
          </div>
        </div>`
      )
      .join("");

    container.querySelectorAll("[data-feed-ref]").forEach((row) => {
      row.addEventListener("click", () => {
        const ref = row.dataset.feedRef;
        if (ref && !ref.startsWith("ERR-")) {
          openInspectorForRef(ref);
        }
      });
    });
  }

  function renderNotifications() {
    const preview = $("latestNotifPreview");
    const full = $("fullNotificationList");

    if (state.notifications.length === 0) {
      preview.innerHTML = `
        <div class="empty-state">
          <p>No notifications yet</p>
          <span>SMS and Push dispatches appear here after checkout.</span>
        </div>`;
      full.innerHTML = `
        <div class="empty-state">
          <p>No notifications recorded yet</p>
          <span>Complete a payment to inspect SMS and Push event payloads.</span>
        </div>`;
      return;
    }

    const renderCard = (n) => `
      <div class="notif-item">
        <div class="notif-top">
          <strong>${escapeHtml(n.title)}</strong>
          <span class="${statusBadgeClass(n.status)}">${escapeHtml(n.status)}</span>
        </div>
        <p>${escapeHtml(n.message)}</p>
        <div class="notif-meta mono">${escapeHtml(n.time)} • ${escapeHtml(n.channels.join(" | "))}</div>
      </div>`;

    preview.innerHTML = state.notifications.slice(0, 4).map(renderCard).join("");

    const filtered = state.notifications.filter((n) => {
      if (state.activeNotifFilter === "ALL") return true;
      if (state.activeNotifFilter === "GUEST") return n.guest;
      return n.filterType === state.activeNotifFilter || n.status === state.activeNotifFilter;
    });

    full.innerHTML =
      filtered.length > 0
        ? filtered.map(renderCard).join("")
        : '<div class="empty-state"><p>No matching notifications for this filter.</p></div>';
  }

  function renderRecentRefChips() {
    const wrap = $("recentRefChips");
    const valid = state.feed.filter((f) => f.paymentReference && f.paymentReference.startsWith("PAY-")).slice(0, 8);
    wrap.innerHTML = "";
    valid.forEach((item) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "chip-btn mono";
      btn.textContent = `${item.paymentReference} (${item.status})`;
      btn.addEventListener("click", () => openInspectorForRef(item.paymentReference));
      wrap.appendChild(btn);
    });
  }

  async function handleOneClickDemo() {
    const suffix = Math.random().toString(36).slice(2, 7);
    const email = `demo_${suffix}@paylink.local`;
    const password = "DemoPassword123!";
    const fullName = `Demo User ${suffix.toUpperCase()}`;

    await refreshCsrf();
    const reg = await apiFetch("POST", "/api/accounts/register", {
      includeCsrf: true,
      body: { fullName, email, password }
    });
    if (!reg.ok) {
      showToast(reg.data?.message || "Demo registration failed", "err");
      return;
    }

    saveStoredCustomer({ ...reg.data, password });
    state.sessionRole = "NONE";
    await ensureCustomerSession();

    const topup = await apiFetch("POST", "/api/wallet/topup", {
      includeCsrf: true,
      scope: "CUSTOMER_SESSION",
      body: { amount: 1000.0, requestId: `DEMO-INIT-${uuid()}` }
    });
    if (topup.ok) {
      state.balance = topup.data;
      showToast(`Demo customer #${reg.data.id} ready with 1,000.00 EGP!`, "ok");
      setFeedback(`Active demo account ${email} funded with 1,000.00 EGP.`, "ok");
    } else {
      showToast("Registered customer, topup returned error.", "warn");
    }

    $("inputAuthEmail").value = email;
    $("inputAuthPassword").value = password;
    await refreshWalletData();
    if ($("tabAuth")?.classList.contains("is-active")) {
      switchTab("tabPay");
    }
  }

  async function handleAddFunds() {
    if (!state.customer) {
      showToast("Create or sign in a customer first (or click 1-Click Demo).", "warn");
      return;
    }
    const amount = Number($("inputTopupAmount").value);
    const channel = $("selectFundingChannel").value;
    if (!amount || amount < 5 || amount > 10000) {
      showToast("Top-up amount must be between 5.00 and 10,000.00 EGP.", "warn");
      return;
    }

    const res = await apiFetch("POST", "/api/wallet/topup", {
      includeCsrf: true,
      scope: "CUSTOMER_SESSION",
      body: { amount, requestId: `${channel}-${uuid()}` }
    });
    if (res.ok) {
      state.balance = res.data;
      showToast(`Added ${formatMoney(amount)} EGP via ${channel}.`, "ok");
      await refreshWalletData();
    } else {
      showToast(res.data?.message || "Top-up failed", "err");
    }
  }

  async function handleInquire(showAlert = true) {
    const meta = getSelectedMeta();
    if (!meta.supportsInquiry) {
      setFeedback("TopUpNet does not expose bill inquiry; enter top-up amount directly.", "warn");
      return;
    }
    const refVal = $("inputAccountRef").value.trim();
    if (!refVal) {
      setFeedback("Enter a biller account/meter reference first.", "err");
      return;
    }
    const res = await apiFetch("POST", "/api/billers/inquire", {
      body: {
        serviceId: meta.serviceId,
        fields: { [meta.fieldKey]: refVal }
      }
    });
    if (res.ok) {
      $("inputAmount").value = Number(res.data.originalAmount).toFixed(2);
      await updateFeeQuote();
      const msg = `Inquiry OK: ${res.data.serviceName} due ${formatMoney(res.data.originalAmount)} EGP (+ ${formatMoney(res.data.feeAmount)} EGP fee).`;
      setFeedback(msg, "ok");
      if (showAlert) showToast(msg, "ok");
    } else {
      const msg = res.data?.message || "Inquiry failed.";
      setFeedback(msg, "err");
      if (showAlert) showToast(msg, "err");
    }
  }

  function buildPaymentPayload(amountOverride = null) {
    const meta = getSelectedMeta();
    const refVal = $("inputAccountRef").value.trim();
    const amount = amountOverride !== null ? amountOverride : Number($("inputAmount").value);
    const mobile = $("inputMobile").value.trim();
    const pushToken = $("inputPushToken").value.trim();
    const guest = $("chkGuestMode").checked;
    const agent = $("chkAgentMode").checked;

    return {
      walletId: state.customer.walletId,
      serviceId: meta.serviceId,
      billerAccountRef: refVal,
      amount,
      fields: { [meta.fieldKey]: refVal },
      mobileNumber: mobile || null,
      pushToken: guest ? null : (pushToken || null),
      guest,
      agent,
      agentWalletId: agent ? state.customer.walletId : null
    };
  }

  async function executeSinglePayment({ idempotencyKey, payload, billerCode }) {
    updatePipeline("IN_FLIGHT", `Executing ${billerCode} checkout…`, "Running…");
    if (billerCode === "ELECTRO_CO" && payload.billerAccountRef === "99999999") {
      setFeedback("Calling ElectroCo meter 99999999 (mock delays 12s -> PayLink timeout at ~10s)…", "warn");
    } else {
      setFeedback(`Submitting ${billerCode} payment…`, "");
    }

    const res = await apiFetch("POST", "/api/payments", {
      scope: "CUSTOMER_HEADER",
      headers: { "Idempotency-Key": idempotencyKey },
      body: payload
    });

    const data = res.data || {};
    const status = data.status || (res.status === 409 ? "CONFLICT" : "REJECTED");

    if (res.status === 409) {
      updatePipeline("REJECTED", "Idempotency Conflict (409): same key used with altered payload.", `${Math.round(res.ms)} ms`);
      setFeedback(`409 Conflict: ${data.message || "Payload mismatch for existing Idempotency-Key."}`, "err");
      showToast("409 Idempotency Conflict triggered!", "warn");
    } else if (status === "COMPLETED") {
      updatePipeline("COMPLETED", `Payment ${data.paymentReference} settled & logged to ledger + RabbitMQ.`, `${Math.round(res.ms)} ms`);
      setFeedback(`Payment ${data.paymentReference} COMPLETED.`, "ok");
      showToast(`Payment ${data.paymentReference} COMPLETED`, "ok");
    } else if (status === "SENT_TO_BILLER") {
      updatePipeline("SENT_TO_BILLER", `Accepted (202): awaiting TopUpNet async webhook callback…`, `${Math.round(res.ms)} ms`);
      setFeedback(`TopUpNet accepted ${data.paymentReference}. Auto-polling async callback…`, "warn");
      pollAsyncPayment(data.paymentReference, billerCode, payload);
    } else if (status === "UNKNOWN") {
      updatePipeline("UNKNOWN", `Biller timed out -> ${data.paymentReference} UNKNOWN; funds remain HELD for Reconciliation.`, `${Math.round(res.ms)} ms`);
      setFeedback(`Timeout recorded: ${data.paymentReference} is UNKNOWN (funds held). Reconcile in Tab 5.`, "warn");
      showToast(`UNKNOWN (${data.paymentReference}) — funds held`, "warn");
    } else if (status === "REFUNDED" || status === "FAILED") {
      updatePipeline(status, `Biller declined -> held funds automatically released to wallet.`, `${Math.round(res.ms)} ms`);
      setFeedback(`${status}: ${data.message || "Biller declined transaction — funds released."}`, "err");
      showToast(`${status}: held funds released`, "warn");
    } else {
      updatePipeline("REJECTED", `Rejected (${data.code || res.status}): ${data.message || "Validation/fraud check failed."}`, `${Math.round(res.ms)} ms`);
      setFeedback(`Rejected (${data.code || res.status}): ${data.message || "Payment rejected."}`, "err");
      showToast(`Rejected: ${data.code || res.status}`, "err");
    }

    recordPaymentInFeed(data, billerCode, res.ms);
    recordNotification(data, billerCode, {
      guest: payload.guest,
      mobileNumber: payload.mobileNumber,
      pushToken: payload.pushToken
    });
    await refreshWalletData();
    return res;
  }

  async function pollAsyncPayment(paymentReference, billerCode, payload) {
    for (let attempt = 1; attempt <= 14; attempt++) {
      await new Promise((r) => setTimeout(r, 650));
      const poll = await apiFetch("GET", `/api/payments/${encodeURIComponent(paymentReference)}`, {
        scope: "CUSTOMER_HEADER",
        logRaw: true
      });
      if (poll.ok && poll.data?.status && poll.data.status !== "SENT_TO_BILLER") {
        updatePipeline(
          poll.data.status,
          `Async callback updated ${paymentReference} -> ${poll.data.status}!`,
          `Callback #${attempt}`
        );
        setFeedback(`Callback settled ${paymentReference} -> ${poll.data.status}.`, "ok");
        showToast(`TopUpNet callback: ${paymentReference} ${poll.data.status}`, "ok");
        recordPaymentInFeed(poll.data, billerCode, 0);
        recordNotification(poll.data, billerCode, {
          guest: payload.guest,
          mobileNumber: payload.mobileNumber,
          pushToken: payload.pushToken
        });
        await refreshWalletData();
        return;
      }
    }
  }

  async function handlePayNow() {
    if (!state.customer) {
      showToast("No active customer — click 1-Click Demo Customer first.", "warn");
      return;
    }
    const refVal = $("inputAccountRef").value.trim();
    if (!refVal) {
      setFeedback("Reference field is required.", "err");
      return;
    }
    const payload = buildPaymentPayload();
    const idempotencyKey = `PAY-UI-${uuid()}`;
    state.lastPaymentRequest = {
      idempotencyKey,
      billerCode: state.selectedBiller,
      payload: JSON.parse(JSON.stringify(payload))
    };
    $("btnIdemReplay").disabled = false;
    $("btnIdemConflict").disabled = false;

    await executeSinglePayment({
      idempotencyKey,
      payload,
      billerCode: state.selectedBiller
    });
  }

  async function handleIdemReplay(conflictMode = false) {
    if (!state.lastPaymentRequest) {
      showToast("Execute at least one payment first to capture an Idempotency-Key.", "warn");
      return;
    }
    const cloned = JSON.parse(JSON.stringify(state.lastPaymentRequest.payload));
    if (conflictMode) {
      cloned.amount = Number((Number(cloned.amount) + 17.5).toFixed(2));
    }
    await executeSinglePayment({
      idempotencyKey: state.lastPaymentRequest.idempotencyKey,
      payload: cloned,
      billerCode: state.lastPaymentRequest.billerCode
    });
  }

  async function ensureCustomerWithBalance(minNeeded = 300) {
    if (!state.customer) {
      await handleOneClickDemo();
      return;
    }
    await refreshWalletData();
    const avail = Number(state.balance?.availableBalance || 0);
    if (avail < minNeeded) {
      await apiFetch("POST", "/api/wallet/topup", {
        includeCsrf: true,
        scope: "CUSTOMER_SESSION",
        body: { amount: 500, requestId: `AUTO-TOPUP-${uuid()}` }
      });
      await refreshWalletData();
    }
  }

    async function handleVelocityBurst() {
    await ensureCustomerWithBalance(200);
    selectBiller("ELECTRO_CO");
    $("inputAccountRef").value = "12345678";
    $("inputAmount").value = "5.00";
    await updateFeeQuote();
    setFeedback("Running 6 rapid 5.00 EGP payments to trigger Velocity Fraud Block…", "warn");

    let blockedAt = null;
    for (let i = 1; i <= 6; i++) {
      const payload = buildPaymentPayload(5.0);
      const res = await apiFetch("POST", "/api/payments", {
        scope: "CUSTOMER_HEADER",
        headers: { "Idempotency-Key": `VEL-${i}-${uuid()}` },
        body: payload
      });
      recordPaymentInFeed(res.data, "ELECTRO_CO", res.ms);
      if (
        res.status === 403 ||
        res.data?.code === "VELOCITY_BLOCKED" ||
        res.data?.code === "ACCOUNT_BLOCKED"
      ) {
        blockedAt = i;
        updatePipeline("REJECTED", `Velocity guardrail blocked account on burst request #${i} (10-min block).`, `6x Burst`);
        break;
      }
    }
    await refreshWalletData();
    if (blockedAt) {
      setFeedback(`Velocity block triggered at payment #${blockedAt}! Unblock account in Operations -> Support Desk.`, "err");
      showToast(`Velocity block triggered on call #${blockedAt}`, "warn");
    } else {
      setFeedback("Burst finished without block (check Limits in Operations -> Reports, Promos & Limits).", "ok");
    }
  }

  async function handleConcurrentRace() {
    await ensureCustomerWithBalance(100);
    const avail = Number(state.balance?.availableBalance || 0);
    const raceAmount = Math.max(10, Math.min(4500, Math.floor(avail * 0.6)));

    selectBiller("ELECTRO_CO");
    $("inputAccountRef").value = "12345678";
    $("inputAmount").value = raceAmount.toFixed(2);
    await updateFeeQuote();
    setFeedback(`Firing 2 simultaneous ${raceAmount.toFixed(2)} EGP payments via Promise.all (HC-04)…`, "warn");

    const p1 = apiFetch("POST", "/api/payments", {
      scope: "CUSTOMER_HEADER",
      headers: { "Idempotency-Key": `RACE-A-${uuid()}` },
      body: buildPaymentPayload(raceAmount)
    });
    const p2 = apiFetch("POST", "/api/payments", {
      scope: "CUSTOMER_HEADER",
      headers: { "Idempotency-Key": `RACE-B-${uuid()}` },
      body: buildPaymentPayload(raceAmount)
    });

    const [r1, r2] = await Promise.all([p1, p2]);
    recordPaymentInFeed(r1.data, "ELECTRO_CO", r1.ms);
    recordPaymentInFeed(r2.data, "ELECTRO_CO", r2.ms);
    updateRawConsole("POST (2x PARALLEL)", "/api/payments", r2.status, Math.max(r1.ms, r2.ms), {
      request1: { http: r1.status, body: r1.data },
      request2: { http: r2.status, body: r2.data }
    });

    const s1 = r1.data?.status || r1.status;
    const s2 = r2.data?.status || r2.status;
    const c1 = r1.data?.code && r1.data.code !== "OK" ? ` (${r1.data.code})` : "";
    const c2 = r2.data?.code && r2.data.code !== "OK" ? ` (${r2.data.code})` : "";

    updatePipeline("COMPLETED", `Row lock serialized race: #1 ${s1}${c1}, #2 ${s2}${c2} — zero negative balance.`, `${Math.round(Math.max(r1.ms, r2.ms))} ms`);
    setFeedback(`Concurrent race (2x ${raceAmount.toFixed(2)} EGP): #1=${s1}${c1}, #2=${s2}${c2}.`, "ok");
    showToast(`Race done: #1 ${s1}, #2 ${s2}`, "ok");
    await refreshWalletData();
  }

  async function openInspectorForRef(ref, scopeOverride = null) {
    switchTab("tabInspector");
    $("inputInspectRef").value = ref;
    if (scopeOverride) $("selectInspectScope").value = scopeOverride;
    await inspectPayment();
  }

  async function inspectPayment() {
    const ref = $("inputInspectRef").value.trim();
    if (!ref) {
      showToast("Enter a payment reference first.", "warn");
      return;
    }
    const viewScope = $("selectInspectScope").value;
    const isSupport = viewScope === "SUPPORT";
    const path = isSupport
      ? `/api/support/payments/${encodeURIComponent(ref)}`
      : `/api/payments/${encodeURIComponent(ref)}`;

    const res = await apiFetch("GET", path, {
      scope: isSupport ? "SUPPORT_SESSION" : "CUSTOMER_HEADER"
    });
    $("inspectorJsonOutput").textContent = JSON.stringify(res.data, null, 2);

    if (res.ok && res.data) {
      state.inspectedPayment = res.data;
      const d = res.data;
      const match = state.feed.find((item) => item.paymentReference === d.paymentReference);
      if (match) {
        match.status = d.status;
        match.message = d.message || d.reasonCode || match.message;
        renderFeed();
      }
      updateKpiCards(d);
      $("inspectorSummaryCard").innerHTML = `
        <div class="kv-grid">
          <div><span class="kv-label">Reference</span><strong class="mono">${escapeHtml(d.paymentReference)}</strong></div>
          <div><span class="kv-label">Status</span><span class="${statusBadgeClass(d.status)}">${escapeHtml(d.status)}</span></div>
          <div><span class="kv-label">Amount</span><strong class="mono">${formatMoney(d.amount)} EGP</strong></div>
          <div><span class="kv-label">Fee</span><strong class="mono">${formatMoney(d.fee)} EGP</strong></div>
          <div><span class="kv-label">Biller / Reason</span><strong>${escapeHtml(d.billerCode || d.reasonCode || d.code || "—")}</strong></div>
          <div><span class="kv-label">Timestamp</span><span class="mono" style="font-size:11.5px;">${escapeHtml(d.createdAt || d.statusChangedAt || "—")}</span></div>
        </div>
        ${d.message ? `<p class="hint-text" style="margin-top:12px;">${escapeHtml(d.message)}</p>` : ""}
      `;
    } else {
      $("inspectorSummaryCard").innerHTML = `<div class="empty-state"><p>Lookup returned HTTP ${res.status}</p><span>${escapeHtml(res.data?.message || "Payment not found")}</span></div>`;
    }
  }

  async function submitRefundRequest(paymentRef, reason) {
    if (!state.customer) {
      showToast("Customer ID required (`X-Customer-Id`).", "warn");
      return;
    }
    const res = await apiFetch("POST", `/api/payments/${encodeURIComponent(paymentRef)}/refunds`, {
      scope: "CUSTOMER_HEADER",
      body: { reason }
    });
    if (res.ok && res.data?.refundReference) {
      $("refundResultBox").classList.remove("is-hidden");
      $("resRefundRef").textContent = res.data.refundReference;
      $("resRefundStatus").textContent = res.data.status;
      $("inputSupportRefundRef").value = res.data.refundReference;
      showToast(`Refund requested: ${res.data.refundReference}`, "ok");
    } else {
      showToast(res.data?.message || "Refund request rejected (payment must be COMPLETED).", "err");
    }
  }

  function switchTab(tabId) {
    document.querySelectorAll(".tab-btn").forEach((btn) => {
      const active = btn.dataset.tab === tabId;
      btn.classList.toggle("is-active", active);
      btn.setAttribute("aria-selected", String(active));
    });
    document.querySelectorAll(".tab-panel").forEach((panel) => {
      panel.classList.toggle("is-active", panel.id === tabId);
    });
    if (tabId === "tabProfile") {
      refreshWalletData();
    }
  }

  async function handleCustomerAuthSubmit(e) {
    e.preventDefault();
    const email = $("inputAuthEmail").value.trim();
    const password = $("inputAuthPassword").value;
    const fullName = $("inputAuthFullName").value.trim();
    if (!email || !password) {
      return showToast("Email and password are required.", "warn");
    }
    await refreshCsrf();

    if (state.authMode === "REGISTER") {
      const res = await apiFetch("POST", "/api/accounts/register", {
        includeCsrf: true,
        body: { fullName: fullName || "PayLink User", email, password }
      });
      if (res.ok) {
        saveStoredCustomer({ ...res.data, password });
        state.sessionRole = "NONE";
        const loggedIn = await ensureCustomerSession();
        showToast(loggedIn ? `Registered & signed in as Customer #${res.data.id}` : `Registered Customer #${res.data.id}`, "ok");
        await refreshWalletData();
        switchTab("tabPay");
      } else {
        showToast(res.data?.message || "Registration error", "err");
      }
    } else {
      const res = await apiFetch("POST", "/api/accounts/login", {
        includeCsrf: true,
        body: { email, password }
      });
      if (res.ok) {
        saveStoredCustomer({ ...res.data, password });
        state.sessionRole = "CUSTOMER";
        await refreshCsrf();
        showToast(`Signed in as ${res.data.email}`, "ok");
        await refreshWalletData();
        switchTab("tabPay");
      } else {
        showToast(res.data?.message || "Login failed", "err");
      }
    }
  }

  async function loadDailyReport() {
    const res = await apiFetch("GET", "/api/admin/billers/reports/daily", { scope: "ADMIN" });
    if (res.ok && res.data) {
      const d = res.data;
      $("repTxCount").textContent = String(d.successfulTransactionCount ?? 0);
      $("repVolume").textContent = `${formatMoney(d.totalBillVolume)} EGP`;
      $("repFees").textContent = `${formatMoney(d.totalFeesCollected)} EGP`;
      $("repCommissions").textContent = `${formatMoney(d.totalAgentCommissions)} EGP`;
      $("repNetRevenue").textContent = `${formatMoney(d.netPlatformRevenue)} EGP`;
      $("repFailuresText").textContent = `Failures by biller (${d.reportDate}): ${JSON.stringify(d.failuresByBiller || {})}`;
    }
  }

  async function loadSystemLimits(logRaw = true) {
    const res = await apiFetch("GET", "/api/admin/billers/limits", { scope: "ADMIN", logRaw });
    if (res.ok && res.data) {
      const l = res.data;
      $("limBasic").value = l.dailyLimitBasic ?? "";
      $("limVerified").value = l.dailyLimitVerified ?? "";
      $("limMin").value = l.minPaymentAmount ?? "";
      $("limMax").value = l.maxPaymentAmount ?? "";
      $("limVelMax").value = l.velocityMaxPayments ?? "";
      $("limVelWin").value = l.velocityWindowSeconds ?? "";
      $("limBlockMin").value = l.velocityBlockMinutes ?? "";
    }
  }

  async function loadAuditLogs() {
    const res = await apiFetch("GET", "/api/admin/billers/audit-logs", { scope: "ADMIN" });
    const tbody = $("auditTableBody");
    if (res.ok && Array.isArray(res.data) && res.data.length > 0) {
      tbody.innerHTML = res.data
        .slice(0, 25)
        .map(
          (row) => `
          <tr>
            <td class="mono" style="font-size:11px;">${escapeHtml(row.createdAt ? row.createdAt.replace("T", " ").slice(0, 19) : "—")}</td>
            <td>${escapeHtml(row.actor)}</td>
            <td><span class="badge badge--neutral">${escapeHtml(row.action)}</span></td>
            <td class="mono">${escapeHtml(row.targetId)}</td>
            <td>${escapeHtml(row.details || "—")}</td>
          </tr>`
        )
        .join("");
    } else {
      tbody.innerHTML = '<tr><td colspan="5" class="table-empty">No catalog audit logs recorded yet.</td></tr>';
    }
  }

  function wireEvents() {
    // Tabs
    document.querySelectorAll(".tab-btn").forEach((btn) => {
      btn.addEventListener("click", () => switchTab(btn.dataset.tab));
    });
    $("btnJumpNotifications").addEventListener("click", () => switchTab("tabNotifications"));
    if ($("headerUserPill")) {
      $("headerUserPill").addEventListener("click", () => {
        switchTab(state.customer ? "tabProfile" : "tabAuth");
      });
    }
    if ($("btnGoToAuth")) {
      $("btnGoToAuth").addEventListener("click", () => switchTab("tabAuth"));
    }
    if ($("btnAuthQuickDemo")) {
      $("btnAuthQuickDemo").addEventListener("click", handleOneClickDemo);
    }

    // Collapsible UI drawers (Top-Up & Sandbox)
    if ($("btnToggleTopup") && $("topupDrawer")) {
      $("btnToggleTopup").addEventListener("click", () => {
        $("topupDrawer").classList.toggle("is-hidden");
      });
    }
    if ($("btnToggleScenarios") && $("scenariosDrawer")) {
      $("btnToggleScenarios").addEventListener("click", () => {
        const drawer = $("scenariosDrawer");
        const hidden = drawer.classList.toggle("is-hidden");
        $("btnToggleScenarios").setAttribute("aria-expanded", String(!hidden));
        if ($("scenariosArrow")) {
          $("scenariosArrow").innerHTML = hidden ? "Show &#9662;" : "Hide &#9652;";
        }
      });
    }

    // Right Activity card switcher (Transactions | Alerts)
    if ($("activitySubTabTx") && $("activitySubTabNotif")) {
      $("activitySubTabTx").addEventListener("click", () => {
        $("activitySubTabTx").classList.add("is-active");
        $("activitySubTabNotif").classList.remove("is-active");
        $("activityPaneTx").classList.remove("is-hidden");
        $("activityPaneNotif").classList.add("is-hidden");
      });
      $("activitySubTabNotif").addEventListener("click", () => {
        $("activitySubTabNotif").classList.add("is-active");
        $("activitySubTabTx").classList.remove("is-active");
        $("activityPaneNotif").classList.remove("is-hidden");
        $("activityPaneTx").classList.add("is-hidden");
      });
    }

    // Operations & Admin 3-way sub-tabs
    const adminTabs = [
      ["adminSubTabSupport", "adminPaneSupport"],
      ["adminSubTabRecon", "adminPaneRecon"],
      ["adminSubTabCatalog", "adminPaneCatalog"]
    ];
    adminTabs.forEach(([btnId, paneId]) => {
      if ($(btnId)) {
        $(btnId).addEventListener("click", () => {
          adminTabs.forEach(([b, p]) => {
            if ($(b)) $(b).classList.toggle("is-active", b === btnId);
            if ($(p)) $(p).classList.toggle("is-hidden", p !== paneId);
          });
        });
      }
    });

    // Header actions
    $("btnHealthBadge").addEventListener("click", checkHealth);
    $("btnNewSession").addEventListener("click", async () => {
      try {
        await apiFetch("POST", "/api/accounts/logout", { includeCsrf: true, logRaw: false });
      } catch {
        // Ignore if no active server session
      }
      saveStoredCustomer(null);
      state.sessionRole = "NONE";
      state.balance = null;
      state.dailyUsage = null;
      state.paymentSummary = null;
      state.feed = [];
      state.notifications = [];
      state.lastPaymentRequest = null;
      state.lastUnknownRef = null;
      $("btnIdemReplay").disabled = true;
      $("btnIdemConflict").disabled = true;
      $("notifCountBadge").textContent = "0";
      if ($("activityNotifPillCount")) $("activityNotifPillCount").textContent = "0";
      $("profCustomerId").textContent = "—";
      $("profWalletId").textContent = "—";
      $("profTier").textContent = "—";
      $("profCounts").textContent = "—";
      $("profLimitLabel").textContent = "0.00 / 5,000.00 EGP";
      $("profLimitBar").style.width = "0%";
      $("refundResultBox").classList.add("is-hidden");
      $("inputInspectRef").value = "";
      $("inspectorSummaryCard").innerHTML = '<div class="empty-state"><p>No payment selected</p><span>Click any payment in Activity or paste a PAY reference above.</span></div>';
      $("inspectorJsonOutput").textContent = "// Inspected payment payload will appear here";
      renderFeed();
      renderNotifications();
      renderRecentRefChips();
      renderLedgerTable([]);
      updateHeaderRolePill();
      updateKpiCards();
      updatePipeline("IDLE", "New clean demo session started.", "Idle");
      await refreshCsrf();
      showToast("Session reset cleanly.", "ok");
    });

    // Biller selector
    document.querySelectorAll(".biller-tile").forEach((tile) => {
      tile.addEventListener("click", () => selectBiller(tile.dataset.biller));
    });

    // Hard case chips
    $("btnPresetBelowMin").addEventListener("click", async () => {
      $("inputAmount").value = "2.00";
      await updateFeeQuote();
      setFeedback("Below-minimum preset (2.00 EGP) loaded — Pay Now returns 422 validation error.", "warn");
    });
    $("btnPresetOverLimit").addEventListener("click", async () => {
      $("inputAmount").value = "15000.00";
      await updateFeeQuote();
      setFeedback("Over single-limit preset (15,000 EGP) loaded — Pay Now returns 422 limit violation.", "warn");
    });
    $("btnPresetOverBalance").addEventListener("click", async () => {
      $("inputAmount").value = "9500.00";
      await updateFeeQuote();
      setFeedback("Over-balance preset (9,500 EGP) loaded — Pay Now returns 422 insufficient funds.", "warn");
    });
    $("btnPresetVelocity").addEventListener("click", handleVelocityBurst);
    $("btnPresetRace").addEventListener("click", handleConcurrentRace);

    // Fee quote reactivity
    $("inputAmount").addEventListener("input", updateFeeQuote);
    $("chkAgentMode").addEventListener("change", updateFeeQuote);

    // Payment actions
    $("btnInquire").addEventListener("click", () => handleInquire(true));
    $("btnPayNow").addEventListener("click", handlePayNow);
    $("btnIdemReplay").addEventListener("click", () => handleIdemReplay(false));
    $("btnIdemConflict").addEventListener("click", () => handleIdemReplay(true));

    // Quick funding
    $("btnAddFunds").addEventListener("click", handleAddFunds);
    $("btnQuickDemo").addEventListener("click", handleOneClickDemo);
    $("btnRefreshAll").addEventListener("click", async () => {
      await checkHealth();
      await refreshWalletData();
      showToast("Metrics refreshed.", "ok");
    });
    $("btnSyncHistory").addEventListener("click", syncWalletPayments);

    // Notifications Tab
    $("btnClearNotifications").addEventListener("click", () => {
      state.notifications = [];
      $("notifCountBadge").textContent = "0";
      if ($("activityNotifPillCount")) $("activityNotifPillCount").textContent = "0";
      renderNotifications();
    });
    $("notifFilterRow").querySelectorAll(".chip-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        $("notifFilterRow").querySelectorAll(".chip-btn").forEach((b) => b.classList.remove("is-active"));
        btn.classList.add("is-active");
        state.activeNotifFilter = btn.dataset.nfilter;
        renderNotifications();
      });
    });

    // Dedicated Auth & Profile Actions
    $("btnShowLoginMode").addEventListener("click", () => {
      state.authMode = "LOGIN";
      $("btnShowLoginMode").classList.add("is-active");
      $("btnShowRegisterMode").classList.remove("is-active");
      $("fieldRegisterName").classList.add("is-hidden");
      $("btnCustomerAuthSubmit").textContent = "Sign In as Customer";
    });
    $("btnShowRegisterMode").addEventListener("click", () => {
      state.authMode = "REGISTER";
      $("btnShowRegisterMode").classList.add("is-active");
      $("btnShowLoginMode").classList.remove("is-active");
      $("fieldRegisterName").classList.remove("is-hidden");
      $("btnCustomerAuthSubmit").textContent = "Register New Customer";
    });
    $("customerAuthForm").addEventListener("submit", handleCustomerAuthSubmit);
    $("btnCustomerLogout").addEventListener("click", async () => {
      await apiFetch("POST", "/api/accounts/logout", { includeCsrf: true });
      state.sessionRole = "NONE";
      saveStoredCustomer(null);
      updateHeaderRolePill();
      updateKpiCards();
      showToast("Logged out customer session.", "ok");
    });
    $("btnReloadLedger").addEventListener("click", refreshWalletData);
    $("refundRequestForm").addEventListener("submit", async (e) => {
      e.preventDefault();
      const ref = $("inputRefundPaymentRef").value.trim();
      const reason = $("inputRefundReason").value.trim();
      if (!ref) return showToast("Enter a payment reference first.", "warn");
      await submitRefundRequest(ref, reason || "Customer refund request");
    });

    // Tab 4 Inspector
    $("inspectorForm").addEventListener("submit", (e) => {
      e.preventDefault();
      inspectPayment();
    });
    $("btnInspectPoll").addEventListener("click", inspectPayment);
    $("btnInspectRefund").addEventListener("click", async () => {
      const ref = $("inputInspectRef").value.trim();
      if (!ref) return showToast("Enter a payment reference first.", "warn");
      await submitRefundRequest(ref, "Refund requested via Payment Inspector");
    });

    // Tab 5 Support
    $("supportLoginForm").addEventListener("submit", async (e) => {
      e.preventDefault();
      state.sessionRole = "NONE";
      const ok = await ensureSupportSession();
      showToast(ok ? "Signed in as Support." : "Support login failed.", ok ? "ok" : "err");
    });
    $("btnSupportLogout").addEventListener("click", async () => {
      await apiFetch("POST", "/api/support/logout", { includeCsrf: true });
      state.sessionRole = "NONE";
      $("supportAuthStatus").textContent = "Support: Signed Out";
      $("supportAuthStatus").className = "badge badge--neutral";
      updateHeaderRolePill();
      showToast("Support logged out.", "ok");
    });
    $("btnSupportVerify").addEventListener("click", async () => {
      const id = $("inputSupportCustomerId").value.trim();
      if (!id) return showToast("Enter Target Customer ID.", "warn");
      const res = await apiFetch("POST", `/api/support/accounts/${id}/verify`, {
        includeCsrf: true,
        scope: "SUPPORT_SESSION",
        body: { reason: $("inputSupportReason").value.trim() || "KYC Verified" }
      });
      if (res.ok) {
        if (state.customer && String(state.customer.id) === String(id)) {
          saveStoredCustomer({ ...state.customer, verificationLevel: "VERIFIED" });
        }
        showToast(`Customer #${id} upgraded to VERIFIED!`, "ok");
      } else {
        showToast(res.data?.message || "Verify failed", "err");
      }
    });
    $("btnSupportBlock").addEventListener("click", async () => {
      const id = $("inputSupportCustomerId").value.trim();
      if (!id) return showToast("Enter Target Customer ID.", "warn");
      const res = await apiFetch("POST", `/api/support/accounts/${id}/block`, {
        includeCsrf: true,
        scope: "SUPPORT_SESSION",
        body: { reason: $("inputSupportReason").value.trim() || "Support block" }
      });
      showToast(res.ok ? `Customer #${id} BLOCKED` : "Block failed", res.ok ? "warn" : "err");
    });
    $("btnSupportUnblock").addEventListener("click", async () => {
      const id = $("inputSupportCustomerId").value.trim();
      if (!id) return showToast("Enter Target Customer ID.", "warn");
      const res = await apiFetch("POST", `/api/support/accounts/${id}/unblock`, {
        includeCsrf: true,
        scope: "SUPPORT_SESSION",
        body: { reason: $("inputSupportReason").value.trim() || "Support unblock" }
      });
      showToast(res.ok ? `Customer #${id} UNBLOCKED` : "Unblock failed", res.ok ? "ok" : "err");
    });
    $("btnSupportCustPayments").addEventListener("click", async () => {
      const id = $("inputSupportCustomerId").value.trim();
      if (!id) return showToast("Enter Target Customer ID.", "warn");
      const res = await apiFetch("GET", `/api/support/accounts/${id}/payments`, { scope: "SUPPORT_SESSION" });
      showToast(res.ok ? `Loaded ${Array.isArray(res.data) ? res.data.length : 0} payment(s) in Raw API Console.` : "Fetch failed", res.ok ? "ok" : "err");
    });
    $("btnSupportApproveRefund").addEventListener("click", async () => {
      const ref = $("inputSupportRefundRef").value.trim();
      if (!ref) return showToast("Enter Refund Reference (RFD-...).", "warn");
      const res = await apiFetch("POST", `/api/support/refunds/${encodeURIComponent(ref)}/approve`, {
        includeCsrf: true,
        scope: "SUPPORT_SESSION",
        body: { note: $("inputSupportRefundNote").value.trim() || "Approved" }
      });
      showToast(res.ok ? `Refund ${ref} APPROVED` : (res.data?.message || "Approve failed"), res.ok ? "ok" : "err");
    });
    $("btnSupportRejectRefund").addEventListener("click", async () => {
      const ref = $("inputSupportRefundRef").value.trim();
      if (!ref) return showToast("Enter Refund Reference (RFD-...).", "warn");
      const res = await apiFetch("POST", `/api/support/refunds/${encodeURIComponent(ref)}/reject`, {
        includeCsrf: true,
        scope: "SUPPORT_SESSION",
        body: { note: $("inputSupportRefundNote").value.trim() || "Rejected" }
      });
      showToast(res.ok ? `Refund ${ref} REJECTED` : (res.data?.message || "Reject failed"), res.ok ? "warn" : "err");
    });

    // Tab 5 Reconciliation
    $("inputReconDate").value = new Date().toISOString().slice(0, 10);
    $("btnFillUnknownRef").addEventListener("click", () => {
      if (state.lastUnknownRef) {
        $("inputReconRefs").value = state.lastUnknownRef;
        showToast(`Filled ${state.lastUnknownRef}`, "ok");
      } else {
        showToast("No UNKNOWN payment yet — test ElectroCo meter 99999999 first.", "warn");
      }
    });
    $("reconForm").addEventListener("submit", async (e) => {
      e.preventDefault();
      const refsRaw = $("inputReconRefs").value.trim();
      const receivedReferences = refsRaw
        ? refsRaw.split(",").map((s) => s.trim()).filter(Boolean)
        : [];
      const res = await apiFetch("POST", "/api/support/reconciliation/run", {
        includeCsrf: true,
        scope: "SUPPORT_SESSION",
        body: {
          billerCode: $("selectReconBiller").value,
          businessDate: $("inputReconDate").value || new Date().toISOString().slice(0, 10),
          complete: $("chkReconComplete").checked,
          receivedReferences
        }
      });
      const tbody = $("reconTableBody");
      const findings = res.data?.findings || [];
      if (res.ok && findings.length > 0) {
        tbody.innerHTML = findings
          .map(
            (f) => `
            <tr>
              <td class="mono">${escapeHtml(f.paymentReference)}</td>
              <td><span class="${statusBadgeClass(f.paylinkStatus)}">${escapeHtml(f.paylinkStatus)}</span></td>
              <td><strong>${escapeHtml(f.settlementOutcome)}</strong></td>
              <td>${escapeHtml(f.recommendation)}</td>
            </tr>`
          )
          .join("");
        showToast(`Reconciliation finished: ${findings.length} finding(s).`, "ok");
      } else {
        tbody.innerHTML = '<tr><td colspan="4" class="table-empty">No open discrepancies or unmatched items found for that biller/date.</td></tr>';
        showToast(res.ok ? "Reconciliation complete: 0 open findings." : "Reconciliation error.", res.ok ? "ok" : "err");
      }
    });

    // Tab 5 Admin
    $("btnLoadDailyReport").addEventListener("click", loadDailyReport);
    $("btnLoadLimits").addEventListener("click", loadSystemLimits);
    $("limitsForm").addEventListener("submit", async (e) => {
      e.preventDefault();
      const res = await apiFetch("PUT", "/api/admin/billers/limits", {
        scope: "ADMIN",
        body: {
          dailyLimitBasic: Number($("limBasic").value),
          dailyLimitVerified: Number($("limVerified").value),
          minPaymentAmount: Number($("limMin").value),
          maxPaymentAmount: Number($("limMax").value),
          velocityMaxPayments: Number($("limVelMax").value),
          velocityWindowSeconds: Number($("limVelWin").value),
          velocityBlockMinutes: Number($("limBlockMin").value)
        }
      });
      showToast(res.ok ? "System limits updated!" : "Limit update failed", res.ok ? "ok" : "err");
    });
    $("btnPresetPromoNow").addEventListener("click", () => {
      const now = new Date(Date.now() - 60000);
      const tomorrow = new Date(Date.now() + 86400000);
      $("inputPromoStart").value = now.toISOString();
      $("inputPromoEnd").value = tomorrow.toISOString();
    });
    $("btnActivatePromo").addEventListener("click", async () => {
      const biller = $("selectPromoBiller").value;
      const start = $("inputPromoStart").value.trim();
      const end = $("inputPromoEnd").value.trim();
      if (!start || !end) return showToast("Fill 24h Window or enter ISO start/end.", "warn");
      const res = await apiFetch(
        "PATCH",
        `/api/admin/billers/${biller}/promotion?promoStart=${encodeURIComponent(start)}&promoEnd=${encodeURIComponent(end)}`,
        { scope: "ADMIN" }
      );
      if (res.ok) {
        showToast(`${biller} zero-fee promotion activated!`, "ok");
        updateFeeQuote();
      } else {
        showToast(res.data?.message || "Failed to update promotion", "err");
      }
    });
    $("btnClearPromo").addEventListener("click", async () => {
      const biller = $("selectPromoBiller").value;
      const res = await apiFetch("PATCH", `/api/admin/billers/${biller}/promotion`, { scope: "ADMIN" });
      if (res.ok) {
        showToast(`${biller} promotion cleared.`, "ok");
        updateFeeQuote();
      }
    });
    $("btnLoadAuditLogs").addEventListener("click", loadAuditLogs);

    // Raw console drawer & copy
    if ($("btnToggleRawConsole") && $("rawConsoleBody")) {
      $("btnToggleRawConsole").addEventListener("click", () => {
        const body = $("rawConsoleBody");
        const hidden = body.classList.toggle("is-hidden");
        $("btnToggleRawConsole").setAttribute("aria-expanded", String(!hidden));
        $("btnToggleRawConsole").innerHTML = hidden ? "View JSON &#9652;" : "Hide JSON &#9662;";
      });
    }
    $("btnCopyRawJson").addEventListener("click", async () => {
      try {
        await navigator.clipboard.writeText($("rawApiOutput").textContent);
        showToast("Copied JSON to clipboard.", "ok");
      } catch {
        showToast("Clipboard copy not permitted in this view.", "warn");
      }
    });
  }

  async function init() {
    wireEvents();
    selectBiller("ELECTRO_CO");
    await Promise.all([checkHealth(), loadCatalogServices(), loadSystemLimits(false), refreshCsrf()]);
    if (state.customer) {
      await refreshWalletData();
      await syncWalletPayments();
    } else {
      updateHeaderRolePill();
      updateKpiCards();
    }
  }

  document.addEventListener("DOMContentLoaded", init);
})();
