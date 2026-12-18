import { withSupabase } from "npm:@supabase/server@^1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, x-client-info, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (body: Record<string, unknown>, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { ...corsHeaders, "Content-Type": "application/json" } });

const handler = withSupabase({ auth: "user" }, async (request, context) => {
  const merchantId = context.userClaims?.id;
  if (!merchantId) return json({ error: "Authentication required." }, 401);

  let body: Record<string, unknown>;
  try { body = await request.json(); } catch { return json({ error: "Invalid request." }, 400); }

  const customerId = String(body.customer_id ?? "");
  const planId = String(body.plan_id ?? "");
  const startsOn = String(body.starts_on ?? "");
  const endsOn = String(body.ends_on ?? "");
  if (!/^[0-9a-f-]{36}$/i.test(customerId) || !/^[0-9a-f-]{36}$/i.test(planId)) {
    return json({ error: "Select a valid customer and billing plan." }, 422);
  }
  if (!/^\d{4}-\d{2}-\d{2}$/.test(startsOn) || !/^\d{4}-\d{2}-\d{2}$/.test(endsOn) || endsOn < startsOn) {
    return json({ error: "A valid start date and end date are required for the recurring agreement." }, 422);
  }

  const { data: profile, error: profileError } = await context.supabase
    .from("merchant_profiles").select("onboarding_status").eq("user_id", merchantId).maybeSingle();
  if (profileError) return json({ error: "Unable to verify merchant approval." }, 500);
  if (!profile || profile.onboarding_status !== "approved") return json({ error: "Merchant approval is required." }, 403);

  const [{ data: customer, error: customerError }, { data: plan, error: planError }] = await Promise.all([
    context.supabaseAdmin.from("billing_customers").select("*").eq("id", customerId).eq("merchant_id", merchantId).maybeSingle(),
    context.supabaseAdmin.from("billing_plans").select("*").eq("id", planId).eq("merchant_id", merchantId).eq("is_active", true).maybeSingle(),
  ]);
  if (customerError || planError) return json({ error: "Unable to load the selected billing details." }, 500);
  if (!customer) return json({ error: "Customer not found." }, 404);
  if (!plan) return json({ error: "Active billing plan not found." }, 404);
  if (!customer.email && !customer.phone_number) return json({ error: "The customer needs an email address or phone number." }, 422);

  const key = Deno.env.get("PESAPAL_CONSUMER_KEY");
  const secret = Deno.env.get("PESAPAL_CONSUMER_SECRET");
  const ipnId = Deno.env.get("PESAPAL_IPN_ID");
  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const environment = (Deno.env.get("PESAPAL_ENVIRONMENT") ?? "sandbox").toLowerCase();
  const baseUrl = environment === "live" ? "https://pay.pesapal.com/v3" : "https://cybqa.pesapal.com/pesapalv3";
  if (!key || !secret || !ipnId || !supabaseUrl) {
    return json({ error: "Pesapal recurring billing is not configured yet. No charge was attempted." }, 503);
  }

  const reference = `UPSUB-${crypto.randomUUID()}`;
  const { data: subscription, error: subscriptionError } = await context.supabaseAdmin
    .from("billing_subscriptions")
    .insert({
      merchant_id: merchantId,
      customer_id: customer.id,
      plan_id: plan.id,
      provider: "pesapal",
      provider_account_reference: reference,
      starts_on: startsOn,
      ends_on: endsOn,
      status: "pending_authorization",
    })
    .select("id")
    .single();
  if (subscriptionError || !subscription) return json({ error: "Unable to create the subscription record." }, 500);

  const callbackUrl = `${supabaseUrl.replace(/\/$/, "")}/functions/v1/pesapal-recurring-ipn`;
  const firstName = String(customer.customer_name).trim().split(/\s+/)[0] || "Customer";
  const lastName = String(customer.customer_name).trim().split(/\s+/).slice(1).join(" ") || " ";
  const dateForPesapal = (value: string) => {
    const [year, month, day] = value.split("-");
    return `${day}-${month}-${year}`;
  };

  try {
    const authResponse = await fetch(`${baseUrl}/api/Auth/RequestToken`, {
      method: "POST",
      headers: { Accept: "application/json", "Content-Type": "application/json" },
      body: JSON.stringify({ consumer_key: key, consumer_secret: secret }),
    });
    const auth = await authResponse.json();
    if (!authResponse.ok || !auth.token) throw new Error("Pesapal authentication failed.");

    const orderResponse = await fetch(`${baseUrl}/api/Transactions/SubmitOrderRequest`, {
      method: "POST",
      headers: { Accept: "application/json", "Content-Type": "application/json", Authorization: `Bearer ${auth.token}` },
      body: JSON.stringify({
        id: reference,
        currency: plan.currency,
        amount: Number(plan.amount_minor) / 100,
        description: `${plan.plan_name} recurring billing`.slice(0, 100),
        callback_url: callbackUrl,
        notification_id: ipnId,
        billing_address: {
          email_address: customer.email ?? "",
          phone_number: customer.phone_number ?? "",
          country_code: "KE",
          first_name: firstName,
          last_name: lastName,
        },
        account_number: reference,
        subscription_details: {
          start_date: dateForPesapal(startsOn),
          end_date: dateForPesapal(endsOn),
          frequency: plan.frequency,
        },
      }),
    });
    const order = await orderResponse.json();
    const redirectUrl = new URL(String(order.redirect_url ?? ""));
    if (!orderResponse.ok || String(order.status) !== "200" || redirectUrl.protocol !== "https:" ||
        !["cybqa.pesapal.com", "pay.pesapal.com"].includes(redirectUrl.hostname)) {
      throw new Error("Pesapal did not return a valid recurring checkout URL.");
    }

    const { error: updateError } = await context.supabaseAdmin
      .from("billing_subscriptions")
      .update({ provider_tracking_id: order.order_tracking_id, updated_at: new Date().toISOString() })
      .eq("id", subscription.id);
    if (updateError) throw new Error("Could not save the provider tracking reference.");

    await context.supabaseAdmin.from("billing_events").insert({
      merchant_id: merchantId,
      subscription_id: subscription.id,
      event_type: "recurring_checkout_created",
      message: "Customer checkout created; subscription remains pending until provider confirms recurring enrollment.",
      metadata: { provider: "pesapal", provider_tracking_id: order.order_tracking_id, reference },
    });

    return json({
      subscription_id: subscription.id,
      authorization_url: redirectUrl.toString(),
      reference,
      provider_tracking_id: order.order_tracking_id,
      status: "pending_authorization",
    });
  } catch (error) {
    await context.supabaseAdmin.from("billing_subscriptions")
      .update({ status: "failed", updated_at: new Date().toISOString() }).eq("id", subscription.id);
    await context.supabaseAdmin.from("billing_events").insert({
      merchant_id: merchantId,
      subscription_id: subscription.id,
      event_type: "recurring_checkout_failed",
      message: "Recurring checkout could not be initialized.",
      metadata: { reason: String(error).slice(0, 180) },
    });
    return json({ error: "Recurring checkout could not be initialized. No subscription was activated." }, 502);
  }
});

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response("ok", { status: 204, headers: corsHeaders });
  if (request.method !== "POST") return json({ error: "Method not allowed." }, 405);
  return handler(request);
});
