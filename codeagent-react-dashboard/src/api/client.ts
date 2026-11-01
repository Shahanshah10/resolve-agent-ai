const BASE =
  (import.meta.env.VITE_API_BASE_URL as string | undefined)?.replace(
    /\/$/,
    "",
  ) ?? "";

const CREDENTIALS_KEY = "codeagent.basicCredentials";
const AUTH_REQUIRED_EVENT = "codeagent:auth-required";

export class ApiError extends Error {
  constructor(
    message: string,
    public status?: number,
  ) {
    super(message);
    this.name = "ApiError";
  }
}

function bytesToBase64(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary);
}

export function saveCredentials(username: string, password: string): void {
  sessionStorage.setItem(CREDENTIALS_KEY, JSON.stringify({ username, password }));
}

export function clearCredentials(): void {
  sessionStorage.removeItem(CREDENTIALS_KEY);
}

export function getCredentials(): { username: string; password: string } | null {
  const encoded = sessionStorage.getItem(CREDENTIALS_KEY);
  if (!encoded) return null;

  try {
    const credentials = JSON.parse(encoded) as { username?: unknown; password?: unknown };
    if (typeof credentials.username === "string" && credentials.username
      && typeof credentials.password === "string" && credentials.password) {
      return { username: credentials.username, password: credentials.password };
    }
  } catch {
    clearCredentials();
    return null;
  }

  clearCredentials();
  return null;
}

function authorizationHeader(): Record<string, string> {
  const credentials = getCredentials();
  if (!credentials) return {};
  const bytes = new TextEncoder().encode(`${credentials.username}:${credentials.password}`);
  return { Authorization: `Basic ${bytesToBase64(bytes)}` };
}

export async function request<T>(
  path: string,
  init: RequestInit = {},
): Promise<T> {
  if (!BASE) {
    console.error("CodeAgent API is not configured", {
      method: (init.method ?? "GET").toUpperCase(),
      path: path.split("?")[0],
    });
    throw new ApiError("VITE_API_BASE_URL is not configured.");
  }

  const correlationId = crypto.randomUUID();
  const method = (init.method ?? "GET").toUpperCase();
  const safePath = path.split("?")[0];
  let response: Response;
  try {
    response = await fetch(`${BASE}${path}`, {
      ...init,
      headers: {
        Accept: "application/json",
        "X-Requested-With": "XMLHttpRequest",
        "X-Correlation-ID": correlationId,
        ...(init.body ? { "Content-Type": "application/json" } : {}),
        ...authorizationHeader(),
        ...init.headers,
      },
      credentials: "include",
    });
  } catch (error) {
    console.error("CodeAgent API request failed", {
      method,
      path: safePath,
      correlationId,
      failure: error instanceof TypeError ? "network" : "request",
    });
    throw error;
  }

  if (!response.ok) {
    console.error("CodeAgent API returned an error", {
      method,
      path: safePath,
      status: response.status,
      correlationId: response.headers.get("X-Correlation-ID") ?? correlationId,
    });
    if (response.status === 401) {
      clearCredentials();
      window.dispatchEvent(new Event(AUTH_REQUIRED_EVENT));
    }
    const body = await response.text().catch(() => "");
    let message = `Request failed (${response.status})`;
    if (body) {
      try {
        const problem = JSON.parse(body) as { title?: unknown; detail?: unknown };
        message = [problem.detail, problem.title]
          .find((value): value is string => typeof value === "string" && value.length > 0) ?? body;
      } catch {
        message = body;
      }
    }
    throw new ApiError(message, response.status);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return response.json() as Promise<T>;
}
