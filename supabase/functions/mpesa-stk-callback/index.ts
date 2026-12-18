import { withSupabase } from "npm:@supabase/server@^1";

function json(body: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
}
function baseUrl(): string {
  return Deno.env.get("DARAJA_ENVIRONMENT")?.toLowerCase() === "production"
    ? "https://api.safaricom.co.ke" : "https://sandbox.safaricom.co.ke";
}
async function accessToken(): Promise<string> {
  const key = Deno.env.get("DARAJA_CONSUMER_KEY")!;
  const secret = Deno.env.get("DARAJA_CONSUMER_SECRET")!;
  const response = await fetch(baseUrl() + "/oauth/v1/generate?grant_type=client_credentials", {
    headers: { Authorization: "Basic " + btoa(key + ":" + secret) },
  });
  const payload = await response.json();
  if (!response.ok || !payload.access_token) throw new Error("Daraja auth failed");
  return String(payload.access_token);
}
async function querySafaricom(checkoutId: string): Promise<Record<string, any>> {
  const shortcode = Deno.env.get("DARAJA_SHORTCODE")!;
  const passkey = Deno.env.get("DARAJA_PASSKEY")!;
  const now = new Date(Date.now() + 3 * 60 * 60 * 1000);
  const timestamp = now.toISOString().replace(/[-:TZ.]/g, "").slice(0, 14);
  const token = await accessToken();
  const response = await fetch(baseUrl() + "/mpesa/stkpushquery/v1/query", {
    method: "POST",
    headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
    body: JSON.stringify({
      BusinessShortCode: shortcode,
      Password: btoa(shortcode + passkey + timestamp),
      Timestamp: timestamp,
      CheckoutRequestID: checkoutId,
    }),
  });
  const payload = await response.json();
  if (!response.ok || String(payload.ResponseCode) !== "0") throw new Error("Daraja query unavailable");
  return payload;
}

const handler = withSupabase({ auth: "none" }, async (request, context) => {
  let payload: Record<string, any>;
  try { payload = await request.json(); } catch { return json({ error: "Invalid callback." }, 400); }
  const callback = payload?.Body?.stkCallback;
  const checkoutId = String(callback?.CheckoutRequestID ?? "");
  if (!checkoutId || checkoutId.length > 120) return json({ received: true });

  const { data: transaction, error } = await context.supabaseAdmin
    .from("payment_transactions")
    .select("id, merchant_id, amount_minor, status")
    .eq("provider", "daraja")
    .eq("provider_transaction_ref", checkoutId)
    .maybeSingle();
  if (error) return json({ error: "Unable to load transaction." }, 500);
  if (!transaction) return json({ received: true });

  if (["authorized", "settled", "refunded"].includes(transaction.status)) {
    return json({ received: true, duplicate: true });
  }

  const resultCode = Number(callback.ResultCode);
  let verified: Record<string, any>;
  try { verified = await querySafaricom(checkoutId); }
  catch { return json({ received: true, reconciliation: "pending" }); }

  const verifiedCode = Number(verified.ResultCode);
  const items = callback.CallbackMetadata?.Item ?? [];
  const itemValue = (name: string) => items.find((item: Record<string, any>) => item.Name === name)?.Value;
  const callbackAmount = Number(itemValue("Amount"));
  const receipt = String(itemValue("MpesaReceiptNumber") ?? "");
  const amountMatches = Number.isFinite(callbackAmount) && callbackAmount * 100 === Number(transaction.amount_minor);

  let nextStatus = "processing";
  let failureCode: string | null = null;
  let failureMessage: string | null = null;

  if (resultCode === 0 && verifiedCode === 0 && amountMatches && receipt) {
    nextStatus = "authorized";
  } else if (resultCode !== 0 && verifiedCode !== 0) {
    nextStatus = resultCode === 1032 ? "cancelled" : "failed";
    failureCode = "daraja_" + resultCode;
    failureMessage = String(callback.ResultDesc ?? verified.ResultDesc ?? "M-Pesa payment was not completed.").slice(0, 220);
  } else if (resultCode === 0 && (!amountMatches || verifiedCode !== 0 || !receipt)) {
    failureCode = "daraja_verification_mismatch";
    failureMessage = "Safaricom callback did not match the verified amount or transaction result.";
  }

  const { data: updated, error: updateError } = await context.supabaseAdmin
    .from("payment_transactions")
    .update({
      status: nextStatus,
      payment_method: "mpesa",
      provider_channel: "mpesa",
      authorized_at: nextStatus === "authorized" ? new Date().toISOString() : null,
      failure_code: failureCode,
      failure_message: failureMessage,
      updated_at: new Date().toISOString(),
    })
    .eq("id", transaction.id)
    .in("status", ["created", "requires_action", "processing"])
    .select("id").maybeSingle();
  if (updateError) return json({ error: "Unable to reconcile transaction." }, 500);

  if (updated) {
    await context.supabaseAdmin.from("transaction_events").insert({
      transaction_id: transaction.id,
      merchant_id: transaction.merchant_id,
      event_type: nextStatus === "authorized" ? "payment_authorized"
        : nextStatus === "failed" ? "payment_failed"
        : nextStatus === "cancelled" ? "payment_cancelled" : "payment_verification_pending",
      event_message: nextStatus === "authorized" ? "Safaricom verified the M-Pesa payment."
        : "Safaricom returned an M-Pesa payment result.",
      metadata: {
        checkout_request_id: checkoutId,
        result_code: resultCode,
        verified_result_code: verifiedCode,
        mpesa_receipt_number: receipt || null,
        callback_amount_kes: Number.isFinite(callbackAmount) ? callbackAmount : null,
        phone_number: itemValue("PhoneNumber") ?? null,
      },
      event_source: "daraja",
    });
  }
  return json({ received: true });
});

Deno.serve((request: Request) => {
  if (request.method === "OPTIONS") return new Response("ok", { status: 204 });
  if (request.method !== "POST") return json({ error: "Method not allowed." }, 405);
  return handler(request);
});
