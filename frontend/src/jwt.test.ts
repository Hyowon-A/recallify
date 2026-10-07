import { describe, expect, it } from "vitest";
import { isTokenExpired } from "./jwt";

const token = (claims: object) =>
  `h.${btoa(JSON.stringify(claims)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "")}.s`;
const now = () => Math.floor(Date.now() / 1000);

describe("isTokenExpired", () => {
  it("accepts a token valid beyond the skew", () => {
    expect(isTokenExpired(token({ exp: now() + 3600 }))).toBe(false);
  });
  it("treats a token inside the 60s skew as expired", () => {
    expect(isTokenExpired(token({ exp: now() + 30 }))).toBe(true);
  });
  it("treats past, missing, and malformed exp as expired", () => {
    expect(isTokenExpired(token({ exp: now() - 1 }))).toBe(true);
    expect(isTokenExpired(token({ sub: "a@b.c" }))).toBe(true);
    expect(isTokenExpired("not-a-jwt")).toBe(true);
    expect(isTokenExpired("h.%%%.s")).toBe(true);
  });
});
