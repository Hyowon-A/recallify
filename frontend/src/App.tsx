import { useEffect, useState, type JSX } from "react";
import { Routes, Route, Navigate } from "react-router-dom";
import { useQueryClient } from "@tanstack/react-query";
import Layout from "./pages/_Layout";
import Landing from "./pages/Landing";
import Dashboard from "./pages/Dashboard";
import Folder from "./pages/Folder";
import LearnMCQ from "./pages/LearnMCQ";
import LearnFlashcard from "./pages/LearnFlashcard";
import Set from "./pages/Set";
import EditSet from "./pages/EditSet";
import Privacy from "./pages/Privacy";
import AuthModal from "./components/AuthModal";
import ProfileModal from "./components/ProfileModal";
import { getUserFromToken, isTokenExpired } from "./jwt";
import { refreshIfNeeded, fetchWithAuth } from "./auth";
import { API_BASE_URL } from "./config";

type User = { name: string; email: string } | null;

// Defined at module level: a component declared inside App gets a new identity on every
// render, which remounts the page (and refetches its data) whenever any App state changes.
function Protected({
  user,
  authReady,
  children,
}: {
  user: User;
  authReady: boolean;
  children: JSX.Element;
}) {
  return !authReady ? <div /> : user ? children : <Navigate to="/" replace />;
}

export default function App() {
  const queryClient = useQueryClient();
  const [user, setUser] = useState<User>(null);
  const [authReady, setAuthReady] = useState(false);
  const [authOpen, setAuthOpen] = useState(false);
  const [authMode, setAuthMode] = useState<"login" | "signup">("login");
  const [profileOpen, setProfileOpen] = useState(false);

  // Hydrate user on load
  useEffect(() => {
    let cancelled = false;

    (async () => {
      try {
        const at = (await refreshIfNeeded()) ?? localStorage.getItem("token");
        if (cancelled) return;

        if (at && !isTokenExpired(at)) {
          const u = getUserFromToken(at);
          if (u) {
            setUser(u);
            localStorage.setItem("email", u.email);
            if (u.name) localStorage.setItem("name", u.name);
            return;
          }
        }

        // not logged in
        localStorage.removeItem("token");
        localStorage.removeItem("refreshToken");
        localStorage.removeItem("email");
        localStorage.removeItem("name");
        setUser(null);
      } finally {
        if (!cancelled) setAuthReady(true); // unblock routing
      }
    })();

    return () => {
      cancelled = true;
    };
  }, []);

  // Openers
  const openLogin = () => {
    setAuthMode("login");
    setAuthOpen(true);
  };
  const openSignup = () => {
    setAuthMode("signup");
    setAuthOpen(true);
  };
  const openProfile = () => setProfileOpen(true);

  // Auth success
  const handleAuthSuccess = ({
    name,
    email,
  }: {
    name: string;
    email: string;
  }) => {
    const u = { name: name, email: email };
    setUser(u);
    localStorage.setItem("email", u.email);
    localStorage.setItem("name", u.name);
    setAuthOpen(false);
  };

  // Logout
  const handleLogout = async () => {
    try {
      await fetchWithAuth(`${API_BASE_URL}/user/logout`, { method: "POST" });
    } catch {
      // logout is best-effort; local state is cleared below
    } finally {
      localStorage.removeItem("token");
      localStorage.removeItem("refreshToken");
      localStorage.removeItem("email");
      localStorage.removeItem("name");
      setUser(null);
      setProfileOpen(false);
      queryClient.clear(); // don't show this account's cached data to the next one
    }
  };

  return (
    <>
      <Layout
        user={user}
        onOpenLogin={openLogin}
        onOpenSignup={openSignup}
        onOpenProfile={openProfile}
      >
        <Routes>
          <Route
            path="/"
            element={
              !authReady ? (
                <Landing onGetStarted={openSignup} />
              ) : user ? (
                <Navigate to="/dashboard" replace />
              ) : (
                <Landing onGetStarted={openSignup} />
              )
            }
          />

          <Route
            path="/dashboard"
            element={
              <Protected user={user} authReady={authReady}>
                <Dashboard />
              </Protected>
            }
          />
          <Route
            path="/library"
            element={<Navigate to="/dashboard" replace />}
          />
          <Route
            path="/folders/:folderPublicId"
            element={
              <Protected user={user} authReady={authReady}>
                <Folder />
              </Protected>
            }
          />
          <Route
            path="/learn/MCQ/:setId"
            element={
              <Protected user={user} authReady={authReady}>
                <LearnMCQ />
              </Protected>
            }
          />
          <Route
            path="/learn/Flashcard/:setId"
            element={
              <Protected user={user} authReady={authReady}>
                <LearnFlashcard />
              </Protected>
            }
          />
          <Route
            path="/sets/:setId"
            element={
              <Protected user={user} authReady={authReady}>
                <Set />
              </Protected>
            }
          />
          <Route
            path="/sets/:setId/MCQ/edit"
            element={
              <Protected user={user} authReady={authReady}>
                <EditSet />
              </Protected>
            }
          />
          <Route
            path="/sets/:setId/Flashcard/edit"
            element={
              <Protected user={user} authReady={authReady}>
                <EditSet />
              </Protected>
            }
          />
          <Route path="/privacy" element={<Privacy />} />
          <Route path="/create" element={<Navigate to="/dashboard" replace />} />

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </Layout>

      {authOpen && (
        <AuthModal
          mode={authMode}
          onClose={() => setAuthOpen(false)}
          onSwitch={setAuthMode}
          onSuccess={handleAuthSuccess}
        />
      )}

      <ProfileModal
        open={profileOpen}
        onClose={() => setProfileOpen(false)}
        user={user ?? { name: "", email: "" }}
        onLogout={handleLogout}
        setUser={setUser}
      />
    </>
  );
}
