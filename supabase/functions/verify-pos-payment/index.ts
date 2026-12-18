import { withSupabase } from "npm:@supabase/server@^1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, x-client-info, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

function json(body: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

const authenticatedHandler = withSupabase({ auth: "user" }, async (request, context) => {
  const userId = context.userClaims?.id;
  if (!userId) return json({ error: "Authentication required." }, 401);

  let body: Record<string, unknown>;
  try {
    body = await request.json();
  } catch {
    return json({ error: "Invalid verification request." }, 400);
  }

  const reference = String(body.reference ?? "").trim();
  if (!/^UP-[0-9a-f-]{36}$/i.test(reference)) {
    return json({ error: "Invalid payment reference." }, 422);
  }

  const { data: transaction, error: transactionError } = await context.supabase
    .from("payment_transactions")
    .select("id, item_description, amount_minor, currency, status, receipt_reference, provider_transaction_ref")
    .eq("merchant_id", userId)
    .eq("provider", "paystack")
    .eq("provider_transaction_ref", reference)
    .maybeSingle();

  if (transactionError) return json({ error: "Unable to load the payment record." }, 500);
  if (!transaction) return json({ error: "Payment record not found." }, 404);

  if (["authorized", "settled", "refunded"].includes(transaction.status)) {
    return json({
      status: transaction.status,
      reference,
      receipt_reference: transaction.receipt_reference,
      item_description: transaction.item_description,
      amount_minor: transaction.amount_minor,
      currency: transaction.currency,
    });
  }

  const paystackSecret = Deno.env.get("PAYSTACK_SECRET_KEY");
  if (!paystackSecret) {
    return json({ error: "Payment verification is not configured. Contact the administrator." }, 503);
  }

  let providerPayload: Record<string, any>;
  try {
    const response = await fetch(
      `https://api.paystack.co/transaction/verify/${encodeURIComponent(reference)}`,
      { headers: { Authorization: `Bearer ${paystackSecret}` } }
    );
    providerPayload = await response.json();
    if (!response.ok || providerPayload?.status !== true || !providerPayload?.data) {
      return json({ error: "Paystack could not verify this payment yet. Try again shortly." }, 502);
    }
  } catch {
    return json({ error: "Payment verification service is temporarily unavailable." }, 502);
  }

  const payment = providerPayload.data;
  const amountMatches = Number(payment.amount) === Number(transaction.amount_minor);
  const currencyMatches = String(payment.currency ?? "").toUpperCase() === transaction.currency;
  const referenceMatches = payment.reference === reference;

  let nextStatus = "processing";
  let failureCode: string | null = null;
  let failureMessage: string | null = null;

  if (!amountMatches || !currencyMatches || !referenceMatches) {
    failureCode = "provider_verification_mismatch";
    failureMessage = "Provider verification did not match the stored amount, currency, or reference.";
  } else if (payment.status === "success") {
    nextStatus = "authorized";
  } else if (payment.status === "failed") {
    nextStatus = "failed";
    failureCode = "provider_payment_failed";
    failureMessage = String(payment.gateway_response ?? "The provider reported a failed payment.").slice(0, 240);
  } else if (payment.status === "abandoned") {
    nextStatus = "cancelled";
    failureCode = "provider_payment_abandoned";
    failureMessage = "The customer did not complete checkout.";
  } else if (payment.status === "reversed") {
    failureCode = "provider_payment_reversed";
    failureMessage = "The provider reports a reversal. Manual reconciliation is required.";
  }

function normalizePaymentMethod(channel: unknown): string {
  const method = String(channel ?? "").toLowerCase();
  return ["card", "mpesa", "airtel_money", "qr"].includes(method)
    ? method
    : "paystack_checkout";
}

  const updateFields: Record<string, unknown> = {
    status: nextStatus,
    payment_method: normalizePaymentMethod(payment.channel),
    card_brand: payment.authorization?.brand ?? null,
    card_last4: payment.authorization?.last4 ?? null,
    provider_channel: payment.channel ?? null,
    failure_code: failureCode,
    failure_message: failureMessage,
    updated_at: new Date().toISOString(),
  };
  if (nextStatus === "authorized") {
    updateFields.authorized_at = payment.paid_at ?? new Date().toISOString();
  }

  const { data: updated, error: updateError } = await context.supabaseAdmin
    .from("payment_transactions")
    .update(updateFields)
    .eq("id", transaction.id)
    .in("status", ["created", "requires_action", "processing", "failed", "cancelled"])
    .select("status")
    .maybeSingle();

  if (updateError) return json({ error: "Unable to update the verified payment record." }, 500);

  let finalStatus = updated?.status;
  if (!finalStatus) {
    const { data: current } = await context.supabase
      .from("payment_transactions")
      .select("status")
      .eq("id", transaction.id)
      .maybeSingle();
    finalStatus = current?.status ?? "processing";
  }

  if (updated) {
    const eventType = nextStatus === "authorized"
      ? "payment_authorized"
      : nextStatus === "failed"
        ? "payment_failed"
        : nextStatus === "cancelled"
          ? "payment_cancelled"
          : "payment_verification_pending";

    const { error: eventError } = await context.supabaseAdmin.from("transaction_events").insert({
      transaction_id: transaction.id,
      merchant_id: userId,
      event_type: eventType,
      event_message: "Payment status verified with Paystack.",
      metadata: {
        reference,
        provider_transaction_id: payment.id ?? null,
        provider_status: payment.status ?? null,
        channel: payment.channel ?? null,
        amount: payment.amount ?? null,
        currency: payment.currency ?? null,
      },
    });
    if (eventError) return json({ error: "Payment was updated but its audit event could not be recorded." }, 500);
  }

  return json({
    status: finalStatus,
    reference,
    receipt_reference: transaction.receipt_reference,
    item_description: transaction.item_description,
    amount_minor: transaction.amount_minor,
    currency: transaction.currency,
    payment_method: payment.channel ?? null,
  });
});

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") {
    return new Response("ok", { status: 204, headers: corsHeaders });
  }
  if (request.method !== "POST") return json({ error: "Method not allowed." }, 405);
  return authenticatedHandler(request);
});
