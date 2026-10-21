import { useEffect, useRef, useState } from "react";
import { AlertCircle, ArrowLeft, Eye, EyeOff, Loader2, X } from "lucide-react";
import { API_BASE_URL } from "../config";
import {useTranslation} from "react-i18next";

type Mode = "login" | "signup";

declare global {
  interface Window {
    google?: {
      accounts: { id: {
        initialize: (options: { client_id: string; callback: (response: { credential: string }) => void }) => void;
        renderButton: (element: HTMLElement, options: { theme: string; size: string; width: number; text: string }) => void;
      } };
    };
  }
}

const focusRing =
  "focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-600";
const labelCls = "mb-1.5 block text-sm font-semibold text-slate-800";
const inputCls = (error: string) =>
  `h-12 w-full rounded-xl border bg-white px-4 text-base text-slate-900 placeholder:text-slate-400 transition-colors focus:outline-none focus:ring-4 disabled:bg-slate-50 disabled:text-slate-500 ${
    error
      ? "border-rose-400 focus:border-rose-500 focus:ring-rose-500/15"
      : "border-slate-200 hover:border-slate-300 focus:border-emerald-500 focus:ring-emerald-500/15"
  }`;
const primaryBtn = `mt-2 flex h-12 w-full items-center justify-center gap-2 rounded-full bg-slate-900 font-semibold text-white shadow-lg shadow-slate-900/10 transition hover:bg-emerald-800 disabled:cursor-not-allowed disabled:opacity-60 ${focusRing}`;
const linkBtn = `rounded font-semibold text-emerald-700 underline-offset-4 hover:text-emerald-900 hover:underline ${focusRing}`;

function FieldError({ id, msg }: { id: string; msg: string }) {
  if (!msg) return null;
  return (
    <p id={id} role="alert" className="mt-1.5 flex items-start gap-1.5 text-sm text-rose-600">
      <AlertCircle aria-hidden className="mt-0.5 h-4 w-4 shrink-0" />
      {msg}
    </p>
  );
}

export default function AuthModal({
  mode,
  onClose,
  onSwitch,
  onSuccess
}: {
  mode: Mode;
  onClose: () => void;
  onSwitch: (m: Mode) => void;
  onSuccess: (user: { email: string; name: string }) => void;
}) {
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [pw, setPw] = useState("");
  const [confirmSignupPw, setConfirmSignupPw] = useState("");
  const [confirmSignupPwError, setConfirmSignupPwError] = useState("");
  const [showPassword, setShowPassword] = useState(false);

  const [emailError, setEmailError] = useState("");
  const [pwError, setPwError] = useState("");
  const [formError, setFormError] = useState(""); // general error (e.g., network)
  const [loading, setLoading] = useState(false);

  const [forgotPw, setForgotPw] = useState(false);
  const [forgotEmail, setForgotEmail] = useState("");
  const [forgotError, setForgotError] = useState("");
  const [forgotStatus, setForgotStatus] = useState<null | "sent" | "verified">(null);
  const [forgotLoading, setForgotLoading] = useState(false);
  const [resetCode, setResetCode] = useState("");

  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [newPwError, setNewPwError] = useState("");
  const [confirmPwError, setConfirmPwError] = useState("");

  const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
  const passwordRegex = /^(?=.*[A-Z])(?=.*\d)\S{10,}$/;

  const { t } = useTranslation();
  const dialogRef = useRef<HTMLDialogElement>(null);
  const googleButtonRef = useRef<HTMLDivElement>(null);

  async function handleGoogleCredential(credential: string) {
    if (loading) return;
    try {
      setLoading(true);
      setFormError("");
      const res = await fetch(`${API_BASE_URL}/user/google`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ credential }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setFormError(data?.error || t("auth.googleError"));
        return;
      }
      localStorage.setItem("token", data.accessToken);
      localStorage.setItem("refreshToken", data.refreshToken);
      localStorage.setItem("email", data.email);
      localStorage.setItem("name", data.name);
      onSuccess({ email: data.email, name: data.name });
    } catch {
      setFormError(t("auth.googleError"));
    } finally {
      setLoading(false);
    }
  }
  const googleCallbackRef = useRef(handleGoogleCredential);
  googleCallbackRef.current = handleGoogleCredential;

  useEffect(() => {
    const clientId = import.meta.env.VITE_GOOGLE_CLIENT_ID;
    if (!clientId || !googleButtonRef.current) return;

    const renderButton = () => {
      if (!window.google || !googleButtonRef.current) return;
      window.google.accounts.id.initialize({
        client_id: clientId,
        callback: ({ credential }) => void googleCallbackRef.current(credential),
      });
      window.google.accounts.id.renderButton(googleButtonRef.current, {
        theme: "outline", size: "large", width: Math.max(200, Math.min(360, googleButtonRef.current.clientWidth)), text: "continue_with",
      });
    };
    const script = document.querySelector<HTMLScriptElement>("#google-identity-script") ?? document.createElement("script");
    if (!script.id) {
      script.id = "google-identity-script";
      script.src = "https://accounts.google.com/gsi/client";
      script.async = true;
      script.defer = true;
      script.onload = () => requestAnimationFrame(renderButton);
      document.head.appendChild(script);
    } else if (window.google) {
      requestAnimationFrame(renderButton);
    } else {
      script.addEventListener("load", () => requestAnimationFrame(renderButton), { once: true });
    }
  }, []);

  // Native modal: focus trap, Escape (fires onClose) and backdrop for free.
  useEffect(() => {
    const d = dialogRef.current;
    if (!d) return;
    if (!d.open) d.showModal();
    d.querySelector<HTMLInputElement>("input")?.focus();
  }, []);

  // Clear field-specific errors as user types
  const onEmailChange = (v: string) => {
    setEmail(v);
    if (emailError) setEmailError("");
    if (formError) setFormError("");
  };
  const onPwChange = (v: string) => {
    setPw(v);
    if (pwError) setPwError("");
    if (formError) setFormError("");
  };
  const onNameChange = (v: string) => setName(v);

  const onNewPwChange = (v: string) => {
    setNewPassword(v);
    if (newPwError) setNewPwError("");
    if (forgotError) setForgotError("");
  };
  const onConfirmPwChange = (v: string) => {
    setConfirmPassword(v);
    if (confirmPwError) setConfirmPwError("");
    if (forgotError) setForgotError("");
  };

  // Reset field + errors when switching tabs
  useEffect(() => {
    setEmailError("");
    setPwError("");
    setFormError("");
  }, [mode]);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (loading) return;

    // trim inputs
    const tEmail = email.trim();
    const tPw = pw.trim();
    const tName = name.trim();

    let valid = true;

    if (!emailRegex.test(tEmail)) {
      setEmailError("Please enter a valid email.");
      valid = false;
    }
    if (!passwordRegex.test(tPw)) {
      setPwError("Password must be 10+ characters with one capital letter and one number.");
      valid = false;
    }
    if (mode === "signup" && tPw !== confirmSignupPw.trim()) {
      setConfirmSignupPwError("Passwords do not match.");
      valid = false;
    }
    if (mode === "signup" && tName.length === 0) {
      setFormError("Please enter your name.");
      valid = false;
    }

    if (!valid) return;

    const endpoint = mode === "login" ? `${API_BASE_URL}/user/login` : `${API_BASE_URL}/user/register`;
    const payload =
      mode === "login" ? { email: tEmail, password: tPw } : { name: tName, email: tEmail, password: tPw };

    try {
      setLoading(true);
      setFormError("");

      const res = await fetch(endpoint, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload)
      });

      const data = await res.json().catch(() => ({}));

      if (!res.ok) {
        // Map server errors to fields
        if (mode === "signup") {
          // common patterns: 409 conflict or backend message includes 'exists'
          if (res.status === 409 || /already|exists/i.test(data?.error || "")) {
            setEmailError("This email is already registered.");
          } else {
            setFormError(data?.error || "Sign up failed. Please try again.");
          }
        } else {
          // login
          if (res.status === 401 || /invalid|wrong/i.test(data?.error || "")) {
            setPwError("Incorrect email or password.");
          } else {
            setFormError(data?.error || "Log in failed. Please try again.");
          }
        }
        return;
      }

      // success
      if (data?.accessToken) localStorage.setItem("token", data.accessToken);
      if (data?.refreshToken) localStorage.setItem("refreshToken", data.refreshToken);

      if (data?.email) localStorage.setItem("email", data.email);
      if (data?.name) localStorage.setItem("name", data.name);

      onSuccess({ email: data.email, name: data.name });
    } catch {
      setFormError("Something went wrong. Please try again.");
    } finally {
      setLoading(false);
    }
  }

  async function handleForgotSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (forgotLoading) return;

    const tEmail = forgotEmail.trim();
    if (!emailRegex.test(tEmail)) {
      setForgotError("Please enter a valid email.");
      return;
    }

    try {
      setForgotLoading(true);
      setForgotError("");
      setForgotStatus(null);

      const res = await fetch(`${API_BASE_URL}/user/sendResetCode`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: tEmail,
      });

      const data = await res.json().catch(() => ({}));

      if (!res.ok) {
        // Common backend responses: 404 if not found (avoid leaking), generic error otherwise
        if (res.status === 404) {
          // For security, still show "sent" to avoid account enumeration
          setForgotStatus("sent");
        } else {
          setForgotError(data?.error || "Failed to send reset email. Please try again.");
        }
        return;
      }

      setForgotStatus("sent");
    } catch {
      setForgotError("Something went wrong. Please try again.");
    } finally {
      setForgotLoading(false);
    }
  }

  async function handleVerifyCode(e: React.FormEvent) {
    e.preventDefault();
    if (forgotLoading) return;

    if (!/^\d{6}$/.test(resetCode)) {
      setForgotError("Enter the 6-digit code.");
      return;
    }

    try {
      setForgotLoading(true);
      setForgotError("");
      const res = await fetch(`${API_BASE_URL}/user/verifyResetCode`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email: forgotEmail.trim(), code: resetCode }),
      });

      const data = await res.json().catch(() => ({}));

      if (!res.ok) {
        setForgotError(data?.error);
        return;
      }
      setForgotStatus("verified");
    } catch {
      setForgotError("Something went wrong. Please try again.");
    } finally {
      setForgotLoading(false);
    }
  }

  async function handleSaveNewPassword(e: React.FormEvent) {
    e.preventDefault();
    if (forgotLoading) return;

    const pw = newPassword.trim();
    const cpw = confirmPassword.trim();

    // client validation
    if (!passwordRegex.test(pw)) {
      setNewPwError("Password must be 10+ characters with one capital letter and one number.");
      return;
    }
    if (pw !== cpw) {
      setConfirmPwError("Passwords do not match.");
      return;
    }

    try {
      setForgotLoading(true);
      setNewPwError("");
      setConfirmPwError("");
      setForgotError("");

      const res = await fetch(`${API_BASE_URL}/user/resetPassword`, {
        method: "PUT",
        headers: {
          "Content-Type": "application/json",
          },
        body: JSON.stringify({email: forgotEmail.trim(), newPassword: newPassword.trim()}),
      });

      const data = await res.json().catch(() => ({}));

      if (!res.ok) {
        setForgotError(data?.error || "Could not reset password.");
        return;
      }

      // success: go back to login view (or close modal)
      setForgotStatus(null);
      setForgotPw(false);
      onSwitch("login");
      setEmail(forgotEmail.trim());
    } catch {
      setForgotError("Something went wrong. Please try again.");
    } finally {
      setForgotLoading(false);
    }
  }

  const openForgot = () => {
    setForgotPw(true);
    setForgotEmail(email); // prefill with whatever they typed
    setForgotError("");
    setForgotStatus(null);
  };

  const revealBtn = (
    <button
      type="button"
      className={`absolute inset-y-0 right-1 my-auto grid h-10 w-10 place-items-center rounded-lg text-slate-500 hover:text-emerald-700 ${focusRing}`}
      onClick={() => setShowPassword(!showPassword)}
      aria-label={showPassword ? t("auth.hidePw") : t("auth.showPw")}
      aria-pressed={showPassword}
    >
      {showPassword ? <EyeOff size={18} aria-hidden="true" /> : <Eye size={18} aria-hidden="true" />}
    </button>
  );

  const pwDescribedBy = pwError ? "auth-password-error" : mode === "signup" ? "auth-password-hint" : undefined;

  return (
    <dialog
      ref={dialogRef}
      onClose={onClose}
      aria-labelledby="auth-title"
      className="w-[calc(100%-2rem)] max-w-[440px] rounded-[28px] bg-white text-slate-900 shadow-2xl shadow-slate-950/20 backdrop:bg-slate-950/50 backdrop:backdrop-blur-sm"
    >
      <div className="p-6 sm:p-8">
        <div className="mb-6 flex items-center justify-between">
          <span className="brand-font text-xl font-bold tracking-tight text-emerald-600">Recallify</span>
          <button
            type="button"
            onClick={onClose}
            aria-label={t("auth.close")}
            className={`-mr-2 grid h-11 w-11 place-items-center rounded-full text-slate-500 transition-colors hover:bg-slate-100 hover:text-slate-900 ${focusRing}`}
          >
            <X aria-hidden className="h-5 w-5" />
          </button>
        </div>

        {!forgotPw ? (
          <>
            <h2 id="auth-title" className="brand-font text-2xl font-bold tracking-tight text-slate-950">
              {mode === "login" ? t("auth.loginTitle") : t("auth.signupTitle")}
            </h2>
            <p className="mt-1.5 text-slate-600">{mode === "login" ? t("auth.loginSub") : t("auth.signupSub")}</p>

            {import.meta.env.VITE_GOOGLE_CLIENT_ID && (
              <div className="mt-6 flex w-full justify-center" ref={googleButtonRef} />
            )}

            <form className="mt-6 space-y-4" onSubmit={handleSubmit} noValidate>
              {mode === "signup" && (
                <div>
                  <label htmlFor="auth-name" className={labelCls}>{t("auth.name")}</label>
                  <input
                    id="auth-name"
                    value={name}
                    onChange={(e) => onNameChange(e.target.value)}
                    placeholder={t("auth.namePh")}
                    className={inputCls("")}
                    autoComplete="name"
                  />
                </div>
              )}

              <div>
                <label htmlFor="auth-email" className={labelCls}>{t("auth.email")}</label>
                <input
                  id="auth-email"
                  value={email}
                  onChange={(e) => onEmailChange(e.target.value)}
                  type="email"
                  placeholder="you@example.com"
                  className={inputCls(emailError)}
                  aria-invalid={!!emailError}
                  aria-describedby={emailError ? "auth-email-error" : undefined}
                  autoComplete="email"
                />
                <FieldError id="auth-email-error" msg={emailError} />
              </div>

              <div>
                <div className="mb-1.5 flex items-center justify-between gap-3">
                  <label htmlFor="auth-password" className="text-sm font-semibold text-slate-800">
                    {t("auth.password")}
                  </label>
                  {mode === "login" && (
                    <button type="button" onClick={openForgot} className={`text-sm ${linkBtn}`}>
                      {t("auth.forgotPw")}
                    </button>
                  )}
                </div>
                <div className="relative">
                  <input
                    id="auth-password"
                    value={pw}
                    onChange={(e) => onPwChange(e.target.value)}
                    type={showPassword ? "text" : "password"}
                    className={`${inputCls(pwError)} pr-12`}
                    aria-invalid={!!pwError}
                    aria-describedby={pwDescribedBy}
                    autoComplete={mode === "login" ? "current-password" : "new-password"}
                  />
                  {revealBtn}
                </div>
                {pwError ? (
                  <FieldError id="auth-password-error" msg={pwError} />
                ) : (
                  mode === "signup" && (
                    <p id="auth-password-hint" className="mt-1.5 text-sm text-slate-500">{t("auth.pwHint")}</p>
                  )
                )}
              </div>

              {mode === "signup" && (
                <div>
                  <label htmlFor="auth-confirm" className={labelCls}>{t("auth.confirmPw")}</label>
                  <input
                    id="auth-confirm"
                    value={confirmSignupPw}
                    onChange={(e) => {
                      setConfirmSignupPw(e.target.value);
                      setConfirmSignupPwError("");
                    }}
                    type={showPassword ? "text" : "password"}
                    className={inputCls(confirmSignupPwError)}
                    aria-invalid={!!confirmSignupPwError}
                    aria-describedby={confirmSignupPwError ? "auth-confirm-error" : undefined}
                    autoComplete="new-password"
                  />
                  <FieldError id="auth-confirm-error" msg={confirmSignupPwError} />
                </div>
              )}

              {formError && (
                <p role="alert" className="flex items-start gap-2 rounded-xl bg-rose-50 px-3.5 py-3 text-sm text-rose-700">
                  <AlertCircle aria-hidden className="mt-0.5 h-4 w-4 shrink-0" />
                  {formError}
                </p>
              )}

              <button className={primaryBtn} disabled={loading}>
                {loading && <Loader2 aria-hidden className="h-4 w-4 animate-spin" />}
                {loading ? (mode === "login" ? "Logging in..." : "Signing up...") : mode === "login" ? t("landing.login") : t("landing.signup")}
              </button>
            </form>

            <p className="mt-6 text-center text-sm text-slate-600">
              {mode === "login" ? t("auth.noAccount") : t("auth.haveAccount")}{" "}
              <button type="button" onClick={() => onSwitch(mode === "login" ? "signup" : "login")} className={linkBtn}>
                {mode === "login" ? t("landing.signup") : t("landing.login")}
              </button>
            </p>
          </>
        ) : (
          // Forgot Password View
          <>
            <h2 id="auth-title" className="brand-font text-2xl font-bold tracking-tight text-slate-950">
              Reset your password
            </h2>
            <p className="mt-1.5 text-slate-600">Enter your email and we’ll send you a 6-digit code.</p>

            <form
              className="mt-6 space-y-4"
              onSubmit={
                forgotStatus === "verified"
                  ? handleSaveNewPassword
                  : forgotStatus === "sent"
                  ? handleVerifyCode
                  : handleForgotSubmit
              }
              noValidate
            >
              <div>
                <label htmlFor="forgot-email" className={labelCls}>Email</label>
                <input
                  id="forgot-email"
                  value={forgotEmail}
                  onChange={(e) => {
                    setForgotEmail(e.target.value);
                    if (forgotError) setForgotError("");
                  }}
                  type="email"
                  placeholder="you@example.com"
                  className={inputCls(forgotError && forgotStatus !== "sent" ? forgotError : "")}
                  aria-invalid={!!forgotError && forgotStatus !== "sent"}
                  autoComplete="email"
                  disabled={forgotStatus === "sent"} // lock after sending
                />
                {forgotStatus !== "sent" && <FieldError id="forgot-email-error" msg={forgotError} />}

                {forgotStatus === "sent" && (
                  <>
                    <p className="mt-3 rounded-xl bg-emerald-50 px-3.5 py-3 text-sm text-emerald-800">
                      If an account exists for this email, a reset code has been sent.
                    </p>

                    <label htmlFor="forgot-code" className={`${labelCls} mt-4`}>Reset code</label>
                    <input
                      id="forgot-code"
                      value={resetCode}
                      onChange={(e) => {
                        const v = e.target.value.replace(/\D/g, "").slice(0, 6);
                        setResetCode(v);
                        if (forgotError) setForgotError("");
                      }}
                      inputMode="numeric"
                      autoComplete="one-time-code"
                      pattern="\d{6}"
                      maxLength={6}
                      placeholder="6-digit code"
                      className={`${inputCls(forgotError)} tracking-[0.3em]`}
                      aria-invalid={!!forgotError}
                    />
                    <FieldError id="forgot-code-error" msg={forgotError} />
                  </>
                )}
              </div>

              {forgotStatus === "verified" && (
                <>
                  <div>
                    <label htmlFor="forgot-new" className={labelCls}>New password</label>
                    <div className="relative">
                      <input
                        id="forgot-new"
                        type={showPassword ? "text" : "password"}
                        className={`${inputCls(newPwError)} pr-12`}
                        value={newPassword}
                        onChange={(e) => onNewPwChange(e.target.value)}
                        autoComplete="new-password"
                      />
                      {revealBtn}
                    </div>
                    {newPwError ? (
                      <FieldError id="forgot-new-error" msg={newPwError} />
                    ) : (
                      <p className="mt-1.5 text-sm text-slate-500">{t("auth.pwHint")}</p>
                    )}
                  </div>
                  <div>
                    <label htmlFor="forgot-confirm" className={labelCls}>Confirm new password</label>
                    <input
                      id="forgot-confirm"
                      type={showPassword ? "text" : "password"}
                      className={inputCls(confirmPwError)}
                      value={confirmPassword}
                      onChange={(e) => onConfirmPwChange(e.target.value)}
                      autoComplete="new-password"
                    />
                    <FieldError id="forgot-confirm-error" msg={confirmPwError} />
                  </div>
                  <FieldError id="forgot-error" msg={forgotError} />
                </>
              )}

              <button className={primaryBtn} disabled={forgotLoading}>
                {forgotLoading && <Loader2 aria-hidden className="h-4 w-4 animate-spin" />}
                {forgotLoading
                  ? forgotStatus === "verified"
                    ? "Saving..."
                    : forgotStatus === "sent"
                    ? "Verifying..."
                    : "Sending..."
                  : forgotStatus === "verified"
                  ? "Save new password"
                  : forgotStatus === "sent"
                  ? "Verify code"
                  : "Send code"}
              </button>
            </form>

            <button
              type="button"
              className={`mx-auto mt-6 flex items-center gap-1.5 rounded text-sm font-semibold text-slate-600 hover:text-slate-900 ${focusRing}`}
              onClick={() => {
                setForgotPw(false);
                setForgotEmail("");
                setForgotError("");
                setForgotStatus(null);
              }}
            >
              <ArrowLeft aria-hidden className="h-4 w-4" />
              Back to log in
            </button>
          </>
        )}
      </div>
    </dialog>
  );
}
