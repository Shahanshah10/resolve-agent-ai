const BASE =
  (import.meta.env.VITE_API_BASE_URL as string | undefined)?.replace(
    /\/$/,
    "",
  ) ?? "";

const CREDENTIALS_KEY = "codeagent.basicCredentials";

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

function authorizationHeader(): Record<string, string> {
  const encoded = sessionStorage.getItem(CREDENTIALS_KEY);
  if (!encoded) return {};

  try {
    const credentials = JSON.parse(encoded) as { username?: unknown; password?: unknown };
    if (typeof credentials.username !== "string" || typeof credentials.password !== "string") {
      return {};
    }
    const bytes = new TextEncoder().encode(`${credentials.username}:${credentials.password}`);
    return { Authorization: `Basic ${bytesToBase64(bytes)}` };
  } catch {
    clearCredentials();
    return {};
  }
}

export async function request<T>(
  path: string,
  init: RequestInit = {},
): Promise<T> {
  if (!BASE) {
    throw new ApiError("VITE_API_BASE_URL is not configured.");
  }

  const response = await fetch(`${BASE}${path}`, {
    ...init,
    headers: {
      Accept: "application/json",
      ...(init.body ? { "Content-Type": "application/json" } : {}),
      ...authorizationHeader(),
      ...init.headers,
    },
    credentials: "include",
  });

  if (!response.ok) {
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

