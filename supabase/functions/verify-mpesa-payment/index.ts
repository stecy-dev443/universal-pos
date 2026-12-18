import { withSupabase } from "npm:@supabase/server@^1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, x-client-info, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
function json(body: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { ...corsHeaders, "Content-Type": "application/json" } });
}
function baseUrl(): string {
  return Deno.env.get("DARAJA_ENVIRONMENT")?.toLowerCase() === "production"
    ? "https://api.safaricom.co.ke" : "https://sandbox.safaricom.co.ke";
}
const handler = withSupabase({ auth: "user" }, async (request, context) => {
  const userId = context.userClaims?.id;
  if (!userId) return json({ error: "Authentication required." }, 401);
  let body: Record<string, unknown>;
  try { body = await request.json(); } catch { return json({ error: "Invalid verification request." }, 400); }
  const reference = String(body.reference ?? "").trim();
  if (!reference.startsWith("MPESA-")) return json({ error: "Invalid M-Pesa reference." }, 422);
  const checkoutId = reference.slice(6);
  const { data: transaction, error } = await context.supabase
    .from("payment_transactions")
    .select("id, item_description, amount_minor, currency, status, receipt_reference, provider_transaction_ref")
    .eq("merchant_id", userId).eq("provider", "daraja")
    .eq("provider_transaction_ref", checkoutId).maybeSingle();
  if (error) return json({ error: "Unable to load the payment record." }, 500);
  if (!transaction) return json({ error: "Payment record not found." }, 404);

  if (!["authorized", "settled", "refunded", "failed", "cancelled"].includes(transaction.status)) {
    const key = Deno.env.get("DARAJA_CONSUMER_KEY");
    const secret = Deno.env.get("DARAJA_CONSUMER_SECRET");
    const shortcode = Deno.env.get("DARAJA_SHORTCODE");
    const passkey = Deno.env.get("DARAJA_PASSKEY");
    if (!key || !secret || !shortcode || !passkey) return json({ error: "Daraja is not configured." }, 503);
    try {
      const tokenResponse = await fetch(baseUrl() + "/oauth/v1/generate?grant_type=client_credentials", {
        headers: { Authorization: "Basic " + btoa(key + ":" + secret) },
      });
      const tokenPayload = await tokenResponse.json();
      if (!tokenResponse.ok || !tokenPayload.access_token) throw new Error("auth");
      const now = new Date(Date.now() + 3 * 60 * 60 * 1000);
      const timestamp = now.toISOString().replace(/[-:TZ.]/g, "").slice(0, 14);
      const queryResponse = await fetch(baseUrl() + "/mpesa/stkpushquery/v1/query", {
        method: "POST",
        headers: { Authorization: "Bearer " + String(tokenPayload.access_token), "Content-Type": "application/json" },
        body: JSON.stringify({
          BusinessShortCode: shortcode,
          Password: btoa(shortcode + passkey + timestamp),
          Timestamp: timestamp,
          CheckoutRequestID: checkoutId,
        }),
      });
      const result = await queryResponse.json();
      if (queryResponse.ok && String(result.ResponseCode) === "0" && result.ResultCode !== undefined) {
        const code = Number(result.ResultCode);
        if (code === 0) {
          const { data: changed } = await context.supabaseAdmin.from("payment_transactions").update({
            status: "authorized",
            payment_method: "mpesa",
            provider_channel: "mpesa",
            authorized_at: new Date().toISOString(),
            failure_code: null,
            failure_message: null,
            updated_at: new Date().toISOString(),
          }).eq("id", transaction.id).in("status", ["created", "requires_action", "processing"]).select("id").maybeSingle();
          if (changed) {
            await context.supabaseAdmin.from("transaction_events").insert({
              transaction_id: transaction.id,
              merchant_id: userId,
              event_type: "payment_authorized",
              event_message: "Safaricom status query verified the M-Pesa payment.",
              metadata: { checkout_request_id: checkoutId, result_code: code, result_description: String(result.ResultDesc ?? "").slice(0, 180) },
              event_source: "daraja",
            });
          }
        } else {
          const nextStatus = code === 1032 ? "cancelled" : "failed";
          await context.supabaseAdmin.from("payment_transactions").update({
            status: nextStatus, failure_code: "daraja_" + code,
            failure_message: String(result.ResultDesc ?? "M-Pesa payment was not completed.").slice(0, 220),
            updated_at: new Date().toISOString(),
          }).eq("id", transaction.id).in("status", ["created", "requires_action", "processing"]);
        }
      }
    } catch {
      return json({ error: "Safaricom could not verify the payment yet. Try again shortly." }, 502);
    }
  }
  const { data: current } = await context.supabase
    .from("payment_transactions")
    .select("status").eq("id", transaction.id).maybeSingle();
  return json({
    status: current?.status ?? transaction.status,
    reference,
    receipt_reference: transaction.receipt_reference,
    item_description: transaction.item_description,
    amount_minor: transaction.amount_minor,
    currency: transaction.currency,
    payment_method: "mpesa",
  });
});
Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response("ok", { status: 204, headers: corsHeaders });
  if (request.method !== "POST") return json({ error: "Method not allowed." }, 405);
  return handler(request);
});
