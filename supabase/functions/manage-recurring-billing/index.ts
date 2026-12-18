import { withSupabase } from "npm:@supabase/server@^1";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, x-client-info, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const reply = (body: Record<string, unknown>, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { ...cors, "Content-Type": "application/json" } });

const handler = withSupabase({ auth: "user" }, async (request, context) => {
  const merchantId = context.userClaims?.id;
  if (!merchantId) return reply({ error: "Authentication required." }, 401);

  let body: Record<string, unknown>;
  try { body = await request.json(); } catch { return reply({ error: "Invalid request body." }, 400); }
  const action = String(body.action ?? "");

  const { data: profile, error: profileError } = await context.supabase
    .from("merchant_profiles").select("onboarding_status").eq("user_id", merchantId).maybeSingle();
  if (profileError) return reply({ error: "Unable to verify merchant approval." }, 500);
  if (!profile || profile.onboarding_status !== "approved") return reply({ error: "Merchant approval is required." }, 403);

  if (action === "dashboard") {
    const [customers, plans, subscriptions, invoices] = await Promise.all([
      context.supabase.from("billing_customers").select("*").order("created_at", { ascending: false }).limit(100),
      context.supabase.from("billing_plans").select("*").order("created_at", { ascending: false }).limit(100),
      context.supabase.from("billing_subscriptions").select("*, billing_customers(customer_name, account_reference), billing_plans(plan_name, amount_minor, currency, frequency)").order("created_at", { ascending: false }).limit(100),
      context.supabase.from("billing_invoices").select("*").order("due_at", { ascending: false }).limit(100),
    ]);
    const error = customers.error || plans.error || subscriptions.error || invoices.error;
    if (error) return reply({ error: "Unable to load recurring billing records." }, 500);
    return reply({ customers: customers.data ?? [], plans: plans.data ?? [], subscriptions: subscriptions.data ?? [], invoices: invoices.data ?? [] });
  }

  if (action === "create_customer") {
    const name = String(body.customer_name ?? "").trim();
    const email = String(body.email ?? "").trim().toLowerCase();
    const phone = String(body.phone_number ?? "").trim();
    const reference = String(body.account_reference ?? "").trim();
    const address = String(body.service_address ?? "").trim();
    if (name.length < 2 || name.length > 120 || (!email && !phone) || reference.length < 1 || reference.length > 80) {
      return reply({ error: "Enter a customer name, phone or email, and a billing account reference." }, 422);
    }
    if (email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return reply({ error: "Enter a valid email address." }, 422);
    const { data, error } = await context.supabase.from("billing_customers").insert({
      merchant_id: merchantId, customer_name: name, email: email || null,
      phone_number: phone || null, account_reference: reference, service_address: address || null,
    }).select("*").single();
    if (error) return reply({ error: error.code === "23505" ? "That account reference is already registered." : "Customer could not be saved." }, 400);
    return reply({ customer: data });
  }

  if (action === "create_plan") {
    const name = String(body.plan_name ?? "").trim();
    const description = String(body.description ?? "").trim();
    const currency = String(body.currency ?? "KES").toUpperCase();
    const frequency = String(body.frequency ?? "").toUpperCase();
    const amountMinor = Number(body.amount_minor);
    if (name.length < 2 || name.length > 100 || !["DAILY", "WEEKLY", "MONTHLY", "YEARLY"].includes(frequency) ||
        !Number.isSafeInteger(amountMinor) || amountMinor < 100 || currency !== "KES") {
      return reply({ error: "Enter a plan name, valid KES amount, and supported billing frequency." }, 422);
    }
    const { data, error } = await context.supabase.from("billing_plans").insert({
      merchant_id: merchantId, plan_name: name, description: description || null,
      currency, amount_minor: amountMinor, frequency,
    }).select("*").single();
    if (error) return reply({ error: "Billing plan could not be saved." }, 400);
    return reply({ plan: data });
  }

  if (action === "toggle_plan") {
    const planId = String(body.plan_id ?? "");
    const isActive = body.is_active === true;
    if (!/^[0-9a-f-]{36}$/i.test(planId)) return reply({ error: "Invalid billing plan." }, 422);
    const { data, error } = await context.supabase.from("billing_plans")
      .update({ is_active: isActive, updated_at: new Date().toISOString() })
      .eq("id", planId).eq("merchant_id", merchantId).select("*").maybeSingle();
    if (error || !data) return reply({ error: "Billing plan could not be updated." }, 400);
    return reply({ plan: data });
  }

  if (action === "cancel_subscription") {
    const subscriptionId = String(body.subscription_id ?? "");
    if (!/^[0-9a-f-]{36}$/i.test(subscriptionId)) return reply({ error: "Invalid subscription." }, 422);
    const { data, error } = await context.supabaseAdmin.from("billing_subscriptions")
      .update({ status: "cancelled", cancelled_at: new Date().toISOString(), updated_at: new Date().toISOString() })
      .eq("id", subscriptionId).eq("merchant_id", merchantId)
      .in("status", ["pending_authorization", "active", "paused", "past_due"])
      .select("id").maybeSingle();
    if (error || !data) return reply({ error: "Subscription could not be cancelled." }, 400);
    await context.supabaseAdmin.from("billing_events").insert({
      merchant_id: merchantId, subscription_id: subscriptionId,
      event_type: "merchant_cancelled_subscription", message: "Merchant cancelled this subscription in Universal POS.",
    });
    return reply({ cancelled: true });
  }

  return reply({ error: "Unsupported recurring billing action." }, 400);
});

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response("ok", { status: 204, headers: cors });
  if (request.method !== "POST") return reply({ error: "Method not allowed." }, 405);
  return handler(request);
});
