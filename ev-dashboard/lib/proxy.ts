import { translate } from "@/lib/i18n";
import { LOCALE_COOKIE, resolveLocale } from "@/lib/i18n/locales";
import { NextRequest, NextResponse } from "next/server";

const titles: Record<number, string> = {
  403: "Forbidden",
  413: "Payload Too Large",
  502: "Bad Gateway",
};

function problem(request: NextRequest, status: number, detail: string) {
  const locale = resolveLocale(
    request.cookies.get(LOCALE_COOKIE)?.value,
    request.headers.get("accept-language"),
  );
  return NextResponse.json(
    { status, title: titles[status], detail: translate(detail, locale) },
    {
      status,
      headers: { "Content-Type": "application/problem+json", "Cache-Control": "no-store" },
    },
  );
}

const ADDRESS = /^[0-9A-Fa-f.:]{2,45}$/;
const MAX_BODY_BYTES = 1_048_576;

async function readBody(request: NextRequest) {
  const reader = request.body?.getReader();
  if (!reader) {
    return undefined;
  }
  const chunks: Uint8Array[] = [];
  let size = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) {
        return Buffer.concat(chunks, size);
      }
      size += value.byteLength;
      if (size > MAX_BODY_BYTES) {
        void reader.cancel().catch(() => {});
        return null;
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }
}

// Contexte de trace W3C posé par le mandataire (Caddy) : transmis au serveur Java pour que
// la requête du navigateur et son traitement côté API forment une seule trace OpenTelemetry.
const TRACEPARENT = /^[0-9a-f]{2}-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2}$/;
const TRACESTATE = /^[\x20-\x7e]{1,512}$/;

function traceContext(request: NextRequest, headers: Headers) {
  const parent = request.headers.get("traceparent")?.trim().toLowerCase();
  if (!parent || !TRACEPARENT.test(parent)) {
    return;
  }
  headers.set("traceparent", parent);
  const state = request.headers.get("tracestate")?.trim();
  if (state && TRACESTATE.test(state)) {
    headers.set("tracestate", state);
  }
}

function forwardedFor(request: NextRequest) {
  const chain = (request.headers.get("x-forwarded-for") ?? "")
    .split(",")
    .map((value) => value.trim())
    .filter((value) => ADDRESS.test(value));
  const client = request.headers.get("x-real-ip")?.trim() || chain.at(-1);
  if (client && ADDRESS.test(client) && chain.at(-1) !== client) {
    chain.push(client);
  }
  return chain.slice(-10).join(", ");
}

export async function proxy(request: NextRequest, path: string) {
  if (
    !/^(api\/v1\/|oauth2\/authorization\/|login\/oauth2\/code\/)/.test(path) ||
    path.split("/").some((segment) => segment === "." || segment === "..")
  ) {
    return new NextResponse(null, { status: 404 });
  }
  const target = new URL(`/${path}`, process.env.EV_SERVER_URL || "http://127.0.0.1:8080");
  target.search = request.nextUrl.search;
  const headers = new Headers();
  for (const key of [
    "cookie",
    "content-type",
    "accept",
    "accept-language",
    "x-xsrf-token",
    "x-charge-token",
    "stripe-signature",
  ]) {
    const value = request.headers.get(key);
    if (value) {
      headers.set(key, value);
    }
  }
  traceContext(request, headers);
  const forwarded = forwardedFor(request);
  if (forwarded) {
    headers.set("x-forwarded-for", forwarded);
  }
  const isMutation = !["GET", "HEAD"].includes(request.method);
  if (isMutation && !["login/oauth2/code/apple", "api/v1/stripe/webhook"].includes(path)) {
    const allowed = new URL(process.env.APP_PUBLIC_URL || request.nextUrl.origin).origin;
    if (request.headers.get("origin") !== allowed) {
      return problem(request, 403, "Origine de la demande non autorisée.");
    }
  }
  try {
    if (Number(request.headers.get("content-length") || 0) > MAX_BODY_BYTES) {
      return problem(request, 413, "La demande est trop volumineuse.");
    }
    const body = isMutation ? await readBody(request) : undefined;
    if (body === null) {
      return problem(request, 413, "La demande est trop volumineuse.");
    }
    if (process.env.EV_LOCAL_TEST_CLASSPATH && process.env.NODE_ENV !== "production") {
      const { localTestRequest } = await import("@/lib/local-test-bridge");
      const result = await localTestRequest({
        method: request.method,
        path: target.pathname + target.search,
        headers: Object.fromEntries(headers.entries()),
        body: body ? body.toString("utf8") : null,
      });
      const response = new NextResponse(
        [204, 205, 304].includes(result.status) ? null : result.body,
        { status: result.status },
      );

      for (const [key, values] of Object.entries(result.headers)) {
        const name = key.toLowerCase();
        if (name === "set-cookie") {
          for (const value of values) {
            response.headers.append(name, value);
          }
        } else if (
          ["content-type", "content-disposition", "location", "retry-after"].includes(name) &&
          values.length
        ) {
          response.headers.set(name, values[values.length - 1]);
        }
      }

      response.headers.set("Cache-Control", "no-store");
      return response;
    }
    const upstream = await fetch(target, {
      method: request.method,
      headers,
      body,
      redirect: "manual",
      cache: "no-store",
      signal: AbortSignal.timeout(90_000),
    });
    const response = new NextResponse(upstream.body, {
      status: upstream.status,
    });
    for (const key of ["content-type", "content-disposition", "location", "retry-after"]) {
      const value = upstream.headers.get(key);
      if (value) {
        response.headers.set(key, value);
      }
    }
    for (const cookie of upstream.headers.getSetCookie()) {
      response.headers.append("set-cookie", cookie);
    }
    response.headers.set("Cache-Control", "no-store");
    return response;
  } catch {
    return problem(
      request,
      502,
      "Le serveur de supervision est indisponible. Vérifiez la connexion et réessayez.",
    );
  }
}
