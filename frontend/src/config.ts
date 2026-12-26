const backend = (import.meta.env.VITE_API_URL || "").replace(/\/+$/, "");

export const API_BASE_URL = `${backend}/api`;
export const READINESS_URL = `${backend}/actuator/health/readiness`;
