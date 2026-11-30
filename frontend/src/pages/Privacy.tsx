import { ArrowLeft } from "lucide-react";
import { useNavigate } from "react-router-dom";

// English only for now; translate if the Korean audience needs it.
const CONTACT_URL = "https://github.com/Hyowon-A/Recallify/issues";

export default function Privacy() {
  const navigate = useNavigate();
  // Opened from the footer: return to that page. Opened directly: go home.
  const goBack = () => (window.history.state?.idx > 0 ? navigate(-1) : navigate("/"));

  return (
    <article className="mx-auto max-w-2xl space-y-4 text-ink-700">
      <button
        type="button"
        onClick={goBack}
        className="inline-flex cursor-pointer items-center gap-1.5 rounded-full text-sm font-semibold text-accent-800 hover:underline focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600"
      >
        <ArrowLeft aria-hidden className="h-4 w-4" />
        Back
      </button>
      <h1 className="text-3xl font-bold tracking-tight text-ink-950">Privacy notice</h1>
      <p>Last updated: 24 November 2026.</p>

      <h2 className="pt-2 text-xl font-semibold text-ink-900">What we store</h2>
      <p>
        Your name, email address, a hashed password (or Google sign-in), and the folders, sets, questions,
        flashcards, study progress and scores you create. Your uploaded PDFs are not kept: we extract the
        text, generate questions from it, and discard the file.
      </p>

      <h2 className="pt-2 text-xl font-semibold text-ink-900">Google Gemini</h2>
      <p>
        When you generate MCQs or flashcards, the text extracted from your PDF is sent to Google's Gemini API,
        which processes it on our behalf to produce the questions. Do not upload documents containing
        personal or confidential information you do not want shared with Google.
      </p>

      <h2 className="pt-2 text-xl font-semibold text-ink-900">Retention and deletion</h2>
      <p>
        We keep your data until you delete your account. Use <strong>Delete account</strong> in your profile
        to permanently remove your account and everything listed above. This cannot be undone.
      </p>

      <h2 className="pt-2 text-xl font-semibold text-ink-900">Your rights</h2>
      <p>
        Under UK GDPR you can ask for access to, correction of, or erasure of your data. Deletion is
        self-service in the app; for anything else, contact us via{" "}
        <a className="text-accent-700 underline" href={CONTACT_URL} target="_blank" rel="noreferrer">
          GitHub issues
        </a>
        .
      </p>
    </article>
  );
}
