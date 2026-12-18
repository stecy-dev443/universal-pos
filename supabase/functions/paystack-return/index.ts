Deno.serve((request: Request) => {
  if (request.method !== "GET") {
    return new Response("Method not allowed.", { status: 405 });
  }

  const url = new URL(request.url);
  const reference = url.searchParams.get("reference") ?? url.searchParams.get("trxref");
  if (!reference || !/^UP-[0-9a-f-]{36}$/i.test(reference)) {
    return new Response("Payment reference is missing or invalid.", { status: 400 });
  }

  const appUrl = new URL("universalpos://payment-result");
  appUrl.searchParams.set("reference", reference);
  const deepLink = appUrl.toString();
  const html = `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <meta http-equiv="refresh" content="0;url=${deepLink}">
  <title>Return to Universal POS</title>
</head>
<body>
  <main>
    <h1>Payment submitted</h1>
    <p>Return to Universal POS to confirm the payment status.</p>
    <p><a href="${deepLink}">Return to Universal POS</a></p>
  </main>
</body>
</html>`;

  return new Response(html, {
    status: 200,
    headers: { "Content-Type": "text/html; charset=utf-8" },
  });
});
