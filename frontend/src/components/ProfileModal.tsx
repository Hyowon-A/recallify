import { useState, useEffect, useRef } from "react";
import { fetchWithAuth } from "../auth";
import { API_BASE_URL } from "../config";
import { X } from "lucide-react";
import SetDeleteModal from "./SetDeleteModal";

export default function ProfileModal({
  open,
  onClose,
  user,
  onLogout,
  setUser,
}: {
  open: boolean;
  onClose: () => void;
  user: { name: string; email: string };
  onLogout: () => void;
  setUser: (u: { name: string; email: string }) => void;
}) {
  const [name, setName] = useState(user.name);
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [editable, setEditable] = useState(false);

  const [currentPwError, setCurrentPwError] = useState("");
  const [newPwError, setNewPwError] = useState("");
  const [confirmPwError, setConfirmPwError] = useState("");
  const [nameError, setNameError] = useState("");
  const [formError, setFormError] = useState("");
  const [deleteOpen, setDeleteOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState("");
  const dialogRef = useRef<HTMLDialogElement>(null);

  const passwordRegex = /^(?=.*[A-Z])(?=.*\d)\S{10,}$/;
  const fieldCls =
    "field-shell h-12 w-full rounded-xl px-4 text-base text-ink-900 focus:outline-none disabled:bg-ink-50 disabled:text-ink-500";

  // Clear field-specific errors as user types
  const onNameChange = (v: string) => {
    setName(v);
    if (nameError) setNameError("");
  }
  const onCurrentPwChange = (v: string) => {
    setCurrentPassword(v);
    if (currentPwError) setCurrentPwError("");
  };
  const onNewPwChange = (v: string) => {
    setNewPassword(v);
    if (newPwError) setNewPwError("");
  };
  const onConfirmPwChange = (v: string) => {
    setConfirmPassword(v);
    if (confirmPwError) setConfirmPwError("");
  };

  useEffect(() => {
    setName(user.name);
    setCurrentPassword("");
    setNewPassword("");
    setConfirmPassword("");
    setEditable(false);
  }, [user]);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (!open) {
      if (dialog.open) dialog.close();
      return;
    }
    if (!dialog.open) dialog.showModal();
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      if (dialog.open) dialog.close();
      document.body.style.overflow = prevOverflow;
    };
  }, [open]);


  async function handleSubmit() {
    let valid = true;

    const body: {
      name?: string;
      currentPassword?: string;
      newPassword?: string;
    } = {};

    if (name.trim() === "") {
      setNameError("Please enter your name.");
      valid = false;
    }
    const changingPassword = Boolean(newPassword.trim());
    if (changingPassword) {
      if (!currentPassword.trim()) {
        setCurrentPwError("Please enter your current password.");
        valid = false;
      }
      // validate new password only if provided
      if (!passwordRegex.test(newPassword)) {
        setNewPwError("Password must be 10+ characters with one capital letter and one number.");
        valid = false;
      }
      if (newPassword !== confirmPassword) {
        setConfirmPwError("New passwords do not match.");
        valid = false;
      }
    }
    if (!valid) return; // X call API if there is an error

    if (name.trim() !== user.name) {
      body.name = name;
    }
    if (changingPassword) {
      body.currentPassword = currentPassword;
      body.newPassword = newPassword;
    }

    // X call API if there is no change
    if (Object.keys(body).length === 0) {
      closeModal();
      setEditable(false);
      return;
    }

    setFormError("");
    const res = await fetchWithAuth(`${API_BASE_URL}/user/edit`, {
      method: "PUT",
      body: JSON.stringify(body),
    });

    // Show server validation errors beside the relevant field.
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      if (data?.detail) {
        if (data.detail.toLowerCase().includes("password")) {
          setCurrentPwError(data.detail);
        } else {
          setFormError(data.detail);
        }
      } else {
        setFormError("Something went wrong. Please try again.");
      }
      return;
    }

    if (data?.name) setName(data.name);
    if (data?.accessToken) localStorage.setItem("token", data.accessToken);
    if (data?.refreshToken) localStorage.setItem("refreshToken", data.refreshToken);
    localStorage.setItem("name", data.name);
    localStorage.setItem("email", data.email);

    setUser({ name: data.name, email: data.email });

    setEditable(false);
    // Clear password fields
    setCurrentPassword("");
    setNewPassword("");
    setConfirmPassword("");

    // Clear all error messages
    setNameError("");
    setCurrentPwError("");
    setNewPwError("");
    setConfirmPwError("");

    closeModal();
  }

  async function handleDelete() {
    setDeleting(true);
    setDeleteError("");
    try {
      const res = await fetchWithAuth(`${API_BASE_URL}/user/me`, { method: "DELETE" });
      if (!res.ok) throw new Error();
      onLogout(); // clears local tokens; its server logout call fails harmlessly
    } catch {
      setDeleteError("Could not delete your account. Please try again.");
    } finally {
      setDeleting(false);
    }
  }

  function closeDeleteConfirm() {
    setDeleteOpen(false);
    setDeleteError("");
  }

  // Revert unsaved edits and leave edit mode.
  function resetEdits() {
        setFormError("");
        // Clear password fields
        setCurrentPassword("");
        setNewPassword("");
        setConfirmPassword("");

        // Revert fields to original user values
        setName(user.name);

        // Clear all error messages
        setNameError("");
        setCurrentPwError("");
        setNewPwError("");
        setConfirmPwError("");

        setEditable(false);

  }

  function closeModal() {
    resetEdits();
    if (dialogRef.current?.open) dialogRef.current.close();
    onClose();
  }

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby="profile-title"
      onCancel={(event) => {
        event.preventDefault();
        closeModal();
      }}
      onClick={(event) => {
        if (event.target === event.currentTarget) closeModal();
      }}
      className={`modal-layer fixed inset-0 m-0 h-full w-full max-h-none max-w-none place-items-center border-0 bg-transparent p-4 backdrop:bg-ink-950/50 ${open ? "grid" : "hidden"}`}
    >
      <div className="surface-card relative max-h-full w-full max-w-md overflow-y-auto rounded-2xl bg-paper p-6 sm:p-8">
        <div className="mb-4 flex items-start justify-between gap-4">
          <h2 id="profile-title" className="text-2xl font-bold tracking-tight text-ink-950">Profile</h2>
          <button type="button" aria-label="Close" onClick={closeModal} className="btn-close">
            <X aria-hidden className="h-5 w-5" />
          </button>
        </div>

        <div className="flex items-center justify-center mb-4">
          <div aria-hidden className="grid h-16 w-16 place-items-center rounded-full bg-accent-700 text-2xl font-bold text-paper">
            {name?.[0]?.toUpperCase() ?? "U"}
          </div>
        </div>

        {/* --- Name --- */}
        <div>
          <label htmlFor="pf-name" className="mb-1.5 block text-sm font-semibold text-ink-800">Name</label>
          <input id="pf-name"
            disabled={!editable}
            className={fieldCls}
            value={name}
            onChange={(e) => onNameChange(e.target.value)}
          />
          {nameError && <p role="alert" className="mt-1.5 text-sm text-ink-950">{nameError}</p>}
        </div>

        {/* --- Email --- */}
        <div>
          <label htmlFor="pf-email" className="mb-1.5 mt-4 block text-sm font-semibold text-ink-800">Email</label>
          <input id="pf-email"
            disabled
            type="email"
            className={fieldCls}
            value={user.email}
          />
        </div>

        {/* --- Password section --- */}
        {editable && (
          <div className="mt-4 space-y-3">
            <div>
              <label htmlFor="pf-cur" className="mb-1.5 block text-sm font-semibold text-ink-800">Current password</label>
              <input id="pf-cur"
                type="password"
                className={fieldCls}
                value={currentPassword}
                onChange={(e) => onCurrentPwChange(e.target.value)}
              />
              {currentPwError && <p role="alert" className="mt-1.5 text-sm text-ink-950">{currentPwError}</p>}
            </div>
            <div>
              <label htmlFor="pf-new" className="mb-1.5 block text-sm font-semibold text-ink-800">New password</label>
              <input id="pf-new"
                type="password"
                className={fieldCls}
                value={newPassword}
                onChange={(e) => onNewPwChange(e.target.value)}
              />
              {newPwError && <p role="alert" className="mt-1.5 text-sm text-ink-950">{newPwError}</p>}
            </div>
            <div>
              <label htmlFor="pf-conf" className="mb-1.5 block text-sm font-semibold text-ink-800">Confirm new password</label>
              <input id="pf-conf"
                type="password"
                className={fieldCls}
                value={confirmPassword}
                onChange={(e) => onConfirmPwChange(e.target.value)}
              />
              {confirmPwError && <p role="alert" className="mt-1.5 text-sm text-ink-950">{confirmPwError}</p>}
            </div>
          </div>
        )}

        {formError && (
          <p role="alert" className="mt-6 rounded-xl border border-ink-300 bg-ink-100 px-3 py-2 text-sm text-ink-950">
            {formError}
          </p>
        )}

        {/* --- Footer Buttons --- */}
        <div className="mt-6 flex flex-wrap items-center justify-between gap-3">
          {!editable && (
            <>
              <button
                type="button"
                onClick={onLogout}
                className="btn-ghost !px-3 !text-accent-700"
              >
                Log out
              </button>
              <button
                type="button"
                onClick={() => setDeleteOpen(true)}
                className="btn-ghost !px-3 !text-ink-950"
              >
                Delete account
              </button>
            </>
          )}

          <div className="ml-auto flex items-center gap-2">
            {editable && (
              <button type="button" onClick={resetEdits} className="btn-ghost">
                Cancel
              </button>
            )}

            {editable ? (
              <button
                type="button"
                onClick={handleSubmit}
                className="btn-primary"
              >
                Save
              </button>
            ) : (
              <button
                type="button"
                onClick={() => setEditable(true)}
                className="btn-ghost !px-3"
              >
                Edit
              </button>
            )}
          </div>
        </div>
      </div>
      <SetDeleteModal
        open={deleteOpen}
        itemName="your account"
        description={deleteError || "Permanently delete your account and all your folders, sets and progress? This cannot be undone."}
        loading={deleting}
        onDelete={handleDelete}
        onClose={closeDeleteConfirm}
      />
    </dialog>
  );
}
