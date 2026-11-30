import { Link } from "react-router-dom";
import { FolderOpen } from "lucide-react";

export type Folder = {
  id: string;
  publicId: string;
  title: string;
  isPublic: boolean;
  mcqSetCount: number;
  flashSetCount: number;
};

export default function FolderCard({ folder }: { folder: Folder }) {
  return (
    <Link
      to={`/folders/${folder.publicId}`}
      state={folder}
      className="surface-card group flex h-full flex-col gap-6 rounded-2xl p-6 transition-shadow hover:border-accent-300 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600"
    >
      <div className="flex items-start gap-3">
        <span className="icon-tile">
          <FolderOpen aria-hidden className="h-5 w-5" />
        </span>
        <h3 className="min-w-0 flex-1 truncate pt-2 text-xl font-bold tracking-tight text-ink-900">
          {folder.title}
        </h3>
        <span className={`shrink-0 pt-2.5 text-sm ${folder.isPublic ? "font-semibold text-accent-700" : "text-ink-600"}`}>
          {folder.isPublic ? "Public" : "Private"}
        </span>
      </div>

      <dl className="mt-auto flex gap-8 text-sm text-ink-600">
        <div>
          <dt>MCQ sets</dt>
          <dd className="text-2xl font-bold tabular-nums text-ink-900">{folder.mcqSetCount}</dd>
        </div>
        <div>
          <dt>Flashcard sets</dt>
          <dd className="text-2xl font-bold tabular-nums text-ink-900">{folder.flashSetCount}</dd>
        </div>
      </dl>
    </Link>
  );
}
