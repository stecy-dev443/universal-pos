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
  return Response.redirect(appUrl.toString(), 302);
});
