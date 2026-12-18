import { createClient } from "npm:@supabase/supabase-js@2";

const json = (body: Record<string, unknown>, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

function periodFor(dateValue: string, frequency: string) {
  const date = new Date(dateValue);
  if (Number.isNaN(date.getTime())) throw new Error("Invalid provider transaction date.");
  const start = new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), date.getUTCDate()));
  const end = new Date(start);
  if (frequency === "DAILY") end.setUTCDate(end.getUTCDate() + 1);
  else if (frequency === "WEEKLY") end.setUTCDate(end.getUTCDate() + 7);
  else if (frequency === "YEARLY") end.setUTCFullYear(end.getUTCFullYear() + 1);
  else end.setUTCMonth(end.getUTCMonth() + 1);
  end.setUTCDate(end.getUTCDate() - 1);
  return { start: start.toISOString().slice(0, 10), end: end.toISOString().slice(0, 10) };
}

Deno.serve(async (request: Request) => {
  if (request.method !== "GET" && request.method !== "POST") return json({ error: "Method not allowed." }, 405);

  const params = new URL(request.url).searchParams;
  let payload: Record<string, unknown> = {};
  if (request.method === "POST") {
    const type = request.headers.get("content-type") ?? "";
    try {
      if (type.includes("application/json")) payload = await request.json();
      else payload = Object.fromEntries(new URLSearchParams(await request.text()).entries());
    } catch { payload = {}; }
  }
  const getValue = (key: string) => String(payload[key] ?? params.get(key) ?? "");
  const trackingId = getValue("OrderTrackingId");
  const merchantReference = getValue("OrderMerchantReference");
  const notificationType = getValue("OrderNotificationType").toUpperCase();
  if (!trackingId || !merchantReference) return json({ error: "Missing Pesapal notification identifiers." }, 400);

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const key = Deno.env.get("PESAPAL_CONSUMER_KEY");
  const secret = Deno.env.get("PESAPAL_CONSUMER_SECRET");
  const environment = (Deno.env.get("PESAPAL_ENVIRONMENT") ?? "sandbox").toLowerCase();
  const baseUrl = environment === "live" ? "https://pay.pesapal.com/v3" : "https://cybqa.pesapal.com/pesapalv3";
  if (!supabaseUrl || !serviceKey || !key || !secret) return json({ error: "Provider integration is not configured." }, 503);

  const db = createClient(supabaseUrl, serviceKey, { auth: { persistSession: false } });
  try {
    const { data: subscription, error: lookupError } = await db
      .from("billing_subscriptions")
      .select("id, merchant_id, customer_id, plan_id, status, provider_tracking_id, provider_account_reference, starts_on, ends_on, billing_plans(plan_name, amount_minor, currency, frequency)")
      .eq("provider_account_reference", merchantReference)
      .eq("provider", "pesapal")
      .maybeSingle();
    if (lookupError) throw lookupError;
    if (!subscription) return json({ orderNotificationType: notificationType, orderTrackingId: trackingId, orderMerchantReference: merchantReference, status: 200 });

    const authResponse = await fetch(`${baseUrl}/api/Auth/RequestToken`, {
      method: "POST",
      headers: { Accept: "application/json", "Content-Type": "application/json" },
      body: JSON.stringify({ consumer_key: key, consumer_secret: secret }),
    });
    const auth = await authResponse.json();
    if (!authResponse.ok || !auth.token) throw new Error("Pesapal authentication failed.");

    const statusResponse = await fetch(
      `${baseUrl}/api/Transactions/GetTransactionStatus?orderTrackingId=${encodeURIComponent(trackingId)}`,
      { headers: { Accept: "application/json", "Content-Type": "application/json", Authorization: `Bearer ${auth.token}` } },
    );
    const payment = await statusResponse.json();
    if (!statusResponse.ok || String(payment.status) !== "200") throw new Error("Unable to verify the Pesapal transaction.");
    if (payment.merchant_reference !== merchantReference || payment.currency !== "KES") {
      throw new Error("Pesapal transaction identifiers or currency did not match.");
    }

    const plan = Array.isArray(subscription.billing_plans) ? subscription.billing_plans[0] : subscription.billing_plans;
    const recurring = notificationType === "RECURRING";
    const completed = String(payment.payment_status_description ?? "").toUpperCase() === "COMPLETED";
    if (recurring && completed) {
      const info = payment.subscription_transaction_info ?? {};
      const amount = Number(info.amount ?? payment.amount);
      if (!Number.isFinite(amount) || amount <= 0) throw new Error("Pesapal returned an invalid recurring amount.");
      const period = periodFor(String(payment.created_date ?? new Date().toISOString()), String(plan.frequency));
      const { data: invoice, error: invoiceError } = await db.from("billing_invoices").insert({
        merchant_id: subscription.merchant_id,
        subscription_id: subscription.id,
        customer_id: subscription.customer_id,
        description: `${plan.plan_name} recurring payment`,
        amount_minor: Math.round(amount * 100),
        currency: "KES",
        billing_period_start: period.start,
        billing_period_end: period.end,
        due_at: new Date(payment.created_date ?? Date.now()).toISOString(),
        status: "paid",
        provider: "pesapal",
        provider_tracking_id: trackingId,
        paid_at: new Date(payment.created_date ?? Date.now()).toISOString(),
      }).select("id").maybeSingle();

      // A duplicate notification is expected to hit the unique period constraint.
      // If the invoice already exists, treat it as successfully processed.
      if (invoiceError && !String(invoiceError.code ?? "").startsWith("23")) throw invoiceError;

      await db.from("billing_subscriptions").update({
        status: "active",
        customer_consent_at: new Date().toISOString(),
        last_billed_at: new Date(payment.created_date ?? Date.now()).toISOString(),
        next_billing_at: null,
        updated_at: new Date().toISOString(),
      }).eq("id", subscription.id);

      await db.from("billing_events").insert({
        merchant_id: subscription.merchant_id,
        subscription_id: subscription.id,
        invoice_id: invoice?.id ?? null,
        event_type: "recurring_payment_confirmed",
        message: "Pesapal confirmed a recurring payment.",
        metadata: { tracking_id: trackingId, amount, currency: payment.currency, correlation_id: info.correlation_id ?? null },
      });
    } else if (notificationType === "IPNCHANGE" && completed) {
      await db.from("billing_events").insert({
        merchant_id: subscription.merchant_id,
        subscription_id: subscription.id,
        event_type: "initial_payment_confirmed",
        message: "Initial checkout payment confirmed; awaiting recurring enrollment notification.",
        metadata: { tracking_id: trackingId, amount: payment.amount, currency: payment.currency },
      });
    } else if (["FAILED", "REVERSED"].includes(String(payment.payment_status_description ?? "").toUpperCase())) {
      await db.from("billing_subscriptions").update({ status: "past_due", updated_at: new Date().toISOString() }).eq("id", subscription.id);
      await db.from("billing_events").insert({
        merchant_id: subscription.merchant_id,
        subscription_id: subscription.id,
        event_type: "recurring_payment_failed",
        message: "Pesapal reported an unsuccessful recurring payment.",
        metadata: { tracking_id: trackingId, provider_status: payment.payment_status_description },
      });
    }

    return json({ orderNotificationType: notificationType, orderTrackingId: trackingId, orderMerchantReference: merchantReference, status: 200 });
  } catch (error) {
    return json({ error: String(error).slice(0, 200), status: 500 }, 500);
  }
});
