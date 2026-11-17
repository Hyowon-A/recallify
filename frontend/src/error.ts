export function errorMessage(error: unknown, fallback: string) {
  return error instanceof Error && error.message ? error.message : fallback;
}

export function isAbortError(error: unknown) {
  return error instanceof Error && error.name === "AbortError";
}

/** Error text from a failed API response: the RFC 7807 `detail`, else the raw body. */
export async function responseError(res: Response) {
  const body = await res.text();
  try {
    return JSON.parse(body).detail || body;
  } catch {
    return body;
  }
}
