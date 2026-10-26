import { Link } from "react-router-dom";
import { FolderOpen, Globe, Lock } from "lucide-react";

export type Folder = {
  id: string;
  publicId: string;
  title: string;
  isPublic: boolean;
  mcqSetCount: number;
  flashSetCount: number;
};

export default function FolderCard({ folder }: { folder: Folder }) {
  const VisibilityIcon = folder.isPublic ? Globe : Lock;

  return (
    <Link
      to={`/folders/${folder.publicId}`}
      state={folder}
      className="surface-card group flex h-full flex-col gap-6 rounded-2xl p-6 transition-shadow hover:border-emerald-300 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-600"
    >
      <div className="flex items-start gap-3">
        <span className="icon-tile">
          <FolderOpen aria-hidden className="h-5 w-5" />
        </span>
        <h3 className="min-w-0 flex-1 truncate pt-2 text-xl font-bold tracking-tight text-slate-900">
          {folder.title}
        </h3>
        <span
          className={`inline-flex shrink-0 items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-semibold ${
            folder.isPublic ? "bg-emerald-100 text-emerald-800" : "bg-slate-100 text-slate-700"
          }`}
        >
          <VisibilityIcon aria-hidden className="h-3.5 w-3.5" />
          {folder.isPublic ? "Public" : "Private"}
        </span>
      </div>

      <dl className="mt-auto flex gap-8 text-sm text-slate-600">
        <div>
          <dt>MCQ sets</dt>
          <dd className="text-2xl font-bold tabular-nums text-slate-900">{folder.mcqSetCount}</dd>
        </div>
        <div>
          <dt>Flash sets</dt>
          <dd className="text-2xl font-bold tabular-nums text-slate-900">{folder.flashSetCount}</dd>
        </div>
      </dl>
    </Link>
  );
}
