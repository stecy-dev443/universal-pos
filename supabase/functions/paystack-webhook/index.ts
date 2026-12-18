import { withSupabase } from "npm:@supabase/server@^1";

function json(body: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

function toHex(bytes: Uint8Array): string {
  return Array.from(bytes, (byte) => byte.toString(16).padStart(2, "0")).join("");
}

async function hmacSha512Hex(secret: string, message: string): Promise<string> {
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-512" },
    false,
    ["sign"],
  );
  const signature = await crypto.subtle.sign(
    "HMAC",
    key,
    new TextEncoder().encode(message),
  );
  return toHex(new Uint8Array(signature));
}

function constantTimeHexEqual(left: string, right: string): boolean {
  const a = left.toLowerCase();
  const b = right.toLowerCase();
  if (!/^[0-9a-f]{128}$/.test(a) || !/^[0-9a-f]{128}$/.test(b)) return false;
  let mismatch = 0;
  for (let index = 0; index < 128; index++) {
    mismatch |= a.charCodeAt(index) ^ b.charCodeAt(index);
  }
  return mismatch === 0;
}

function parsePaystackSignature(header: string): { timestamp: number; signatures: string[] } | null {
  let timestamp: number | null = null;
  const signatures: string[] = [];

  for (const part of header.split(",")) {
    const separator = part.indexOf("=");
    if (separator < 1) continue;
    const name = part.slice(0, separator).trim();
    const value = part.slice(separator + 1).trim();

    if (name === "t") {
      if (timestamp !== null || !/^\d+$/.test(value)) return null;
      timestamp = Number(value);
    } else if (name === "v1") {
      const colon = value.indexOf(":");
      if (colon < 1) continue;
      const signature = value.slice(colon + 1).trim().toLowerCase();
      if (/^[0-9a-f]{128}$/.test(signature)) signatures.push(signature);
    }
  }

  if (timestamp === null || !Number.isSafeInteger(timestamp) || signatures.length === 0) {
    return null;
  }
  return { timestamp, signatures };
}

function normalizePaymentMethod(channel: unknown): string {
  const method = String(channel ?? "").toLowerCase();
  return ["card", "mpesa", "airtel_money", "qr"].includes(method)
    ? method
    : "paystack_checkout";
}

async function verifyWebhookSignature(request: Request, rawBody: string): Promise<boolean | "misconfigured"> {
  const modernHeader = request.headers.get("Paystack-Signature");
  if (modernHeader) {
    const secrets = [
      Deno.env.get("PAYSTACK_WEBHOOK_SECRET"),
      Deno.env.get("PAYSTACK_WEBHOOK_SECRET_PREVIOUS"),
    ].filter((value): value is string => Boolean(value));

    if (secrets.length === 0) return "misconfigured";

    const parsed = parsePaystackSignature(modernHeader);
    if (!parsed) return false;

    const now = Math.floor(Date.now() / 1000);
    if (Math.abs(now - parsed.timestamp) > 300) return false;

    const signedPayload = `${parsed.timestamp}.${rawBody}`;
    for (const signature of parsed.signatures) {
      for (const secret of secrets) {
        const expected = await hmacSha512Hex(secret, signedPayload);
        if (constantTimeHexEqual(signature, expected)) return true;
      }
    }
    return false;
  }

  const legacyHeader = request.headers.get("x-paystack-signature");
  if (!legacyHeader) return false;
  const legacySecret = Deno.env.get("PAYSTACK_SECRET_KEY");
  if (!legacySecret) return "misconfigured";

  const expected = await hmacSha512Hex(legacySecret, rawBody);
  return constantTimeHexEqual(legacyHeader, expected);
}

const webhookHandler = withSupabase({ auth: "none" }, async (request, context) => {
  const rawBody = await request.text();
  if (rawBody.length > 1_000_000) return json({ error: "Webhook payload too large." }, 413);

  const signatureValid = await verifyWebhookSignature(request, rawBody);
  if (signatureValid === "misconfigured") {
    return json({ error: "Webhook signing secret is not configured." }, 503);
  }
  if (!signatureValid) return json({ error: "Invalid webhook signature." }, 401);

  let payload: Record<string, any>;
  try {
    payload = JSON.parse(rawBody);
  } catch {
    return json({ error: "Invalid webhook payload." }, 400);
  }

  const eventName = String(payload.event ?? "");
  const data = payload.data ?? {};
  const reference = String(
    eventName === "refund.processed"
      ? data.transaction_reference ?? data.transaction?.reference ?? data.reference ?? ""
      : data.reference ?? data.transaction?.reference ?? "",
  ).trim();

  if (!reference) return json({ received: true });

  const { data: transaction, error: transactionError } = await context.supabaseAdmin
    .from("payment_transactions")
    .select("id, merchant_id, amount_minor, currency, status, receipt_reference")
    .eq("provider", "paystack")
    .eq("provider_transaction_ref", reference)
    .maybeSingle();

  if (transactionError) return json({ error: "Unable to load payment record." }, 500);
  if (!transaction) return json({ received: true });

  const providerEventKey = `${eventName}:${String(data.id ?? reference)}`;
  const eventType = eventName === "charge.success"
    ? "payment_authorized"
    : eventName === "refund.processed"
      ? "payment_refunded"
      : null;

  if (!eventType) return json({ received: true });

  const { data: existingEvent, error: existingEventError } = await context.supabaseAdmin
    .from("transaction_events")
    .select("id")
    .eq("transaction_id", transaction.id)
    .in("event_type", [eventType, "payment_verification_mismatch"])
    .eq("metadata->>provider_event_key", providerEventKey)
    .maybeSingle();

  if (existingEventError) return json({ error: "Unable to check webhook idempotency." }, 500);
  if (existingEvent) return json({ received: true, duplicate: true });

  if (eventName === "charge.success") {
    const amountMatches = Number(data.amount) === Number(transaction.amount_minor);
    const currencyMatches = String(data.currency ?? "").toUpperCase() === transaction.currency;

    if (!amountMatches || !currencyMatches) {
      const { error: mismatchError } = await context.supabaseAdmin
        .from("payment_transactions")
        .update({
          status: "processing",
          failure_code: "provider_amount_currency_mismatch",
          failure_message: "Provider webhook did not match the stored amount or currency.",
          updated_at: new Date().toISOString(),
        })
        .eq("id", transaction.id)
        .in("status", ["created", "requires_action", "processing", "failed", "cancelled"]);

      if (mismatchError) return json({ error: "Unable to record payment mismatch." }, 500);

      const { error: eventError } = await context.supabaseAdmin.from("transaction_events").insert({
        transaction_id: transaction.id,
        merchant_id: transaction.merchant_id,
        event_type: "payment_verification_mismatch",
        event_message: "Paystack webhook amount or currency did not match the payment record.",
        metadata: {
          provider_event_key: providerEventKey,
          reference,
          provider_amount: data.amount ?? null,
          provider_currency: data.currency ?? null,
        },
      });
      if (eventError) return json({ error: "Unable to record payment audit event." }, 500);
      return json({ received: true });
    }

    if (!["authorized", "settled"].includes(transaction.status)) {
      const { error: updateError } = await context.supabaseAdmin
        .from("payment_transactions")
        .update({
          status: "authorized",
          payment_method: normalizePaymentMethod(data.channel),
          authorized_at: data.paid_at ?? new Date().toISOString(),
          card_brand: data.authorization?.brand ?? null,
          card_last4: data.authorization?.last4 ?? null,
          provider_channel: data.channel ?? null,
          failure_code: null,
          failure_message: null,
          updated_at: new Date().toISOString(),
        })
        .eq("id", transaction.id)
        .in("status", ["created", "requires_action", "processing"]);

      if (updateError) return json({ error: "Unable to update payment status." }, 500);
    }
  }

  let refundAmountMinor: number | null = null;
  let cumulativeRefundAmountMinor: number | null = null;
  let refundStatus: "refunded" | "partially_refunded" | null = null;

  if (eventName === "refund.processed") {
    const rawRefundAmount = data.amount ?? data.deducted_amount;
    const parsedRefundAmount = Number(rawRefundAmount);
    if (Number.isSafeInteger(parsedRefundAmount) && parsedRefundAmount > 0) {
      refundAmountMinor = parsedRefundAmount;
    }

    const { data: previousRefundEvents, error: previousRefundError } = await context.supabaseAdmin
      .from("transaction_events")
      .select("metadata")
      .eq("transaction_id", transaction.id)
      .eq("event_type", "payment_refunded");

    if (previousRefundError) return json({ error: "Unable to reconcile previous refunds." }, 500);

    const previousTotal = (previousRefundEvents ?? []).reduce((total: number, event: Record<string, any>) => {
      const amount = Number(event.metadata?.refund_amount_minor ?? 0);
      return Number.isSafeInteger(amount) && amount > 0 ? total + amount : total;
    }, 0);

    if (refundAmountMinor !== null) {
      cumulativeRefundAmountMinor = previousTotal + refundAmountMinor;
      refundStatus = cumulativeRefundAmountMinor >= Number(transaction.amount_minor)
        ? "refunded"
        : "partially_refunded";
    } else {
      // A processed refund is never labelled fully refunded without a verified amount.
      cumulativeRefundAmountMinor = previousTotal;
      refundStatus = "partially_refunded";
    }

    if (transaction.status !== "refunded") {
      const { error: refundError } = await context.supabaseAdmin
        .from("payment_transactions")
        .update({
          status: refundStatus,
          failure_code: refundAmountMinor === null ? "refund_amount_reconciliation_required" : null,
          failure_message: refundAmountMinor === null
            ? "Paystack processed a refund but its amount was missing; reconcile the refund total."
            : null,
          updated_at: new Date().toISOString(),
        })
        .eq("id", transaction.id)
        .in("status", [
          "created",
          "requires_action",
          "processing",
          "authorized",
          "settled",
          "failed",
          "cancelled",
          "partially_refunded",
        ]);

      if (refundError) return json({ error: "Unable to update refund status." }, 500);
    }
  }

  const { error: eventError } = await context.supabaseAdmin.from("transaction_events").insert({
    transaction_id: transaction.id,
    merchant_id: transaction.merchant_id,
    event_type: eventType,
    event_message: eventName === "charge.success"
      ? "Paystack confirmed the payment."
      : refundStatus === "refunded"
        ? "Paystack confirmed the full refund."
        : refundAmountMinor === null
          ? "Paystack confirmed a refund; the total requires reconciliation."
          : "Paystack confirmed a partial refund.",
    metadata: {
      provider_event_key: providerEventKey,
      reference,
      provider_transaction_id: data.id ?? null,
      provider_status: data.status ?? null,
      amount: data.amount ?? null,
      refund_amount_minor: refundAmountMinor,
      cumulative_refund_amount_minor: cumulativeRefundAmountMinor,
      refund_reconciliation_required: eventName === "refund.processed" && refundAmountMinor === null,
      currency: data.currency ?? null,
      channel: data.channel ?? null,
    },
  });

  if (eventError) return json({ error: "Unable to record webhook audit event." }, 500);
  return json({ received: true });
});

Deno.serve((request: Request) => {
  if (request.method === "OPTIONS") {
    return new Response("ok", { status: 204 });
  }
  if (request.method !== "POST") return json({ error: "Method not allowed." }, 405);
  return webhookHandler(request);
});
