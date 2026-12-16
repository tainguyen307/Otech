import { Flag, LoaderCircle, X } from "lucide-react";
import { useId, useRef, useState } from "react";
import { apiErrorMessage, apiFetch } from "../lib/api";

export default function ReportAction({ targetType, targetId, user, onAuth }) {
  const id = useId();
  const dialogRef = useRef(null);
  const [reason, setReason] = useState("");
  const [error, setError] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isSubmitted, setIsSubmitted] = useState(false);

  function openDialog() {
    if (!user) {
      onAuth();
      return;
    }
    setError("");
    if (dialogRef.current && !dialogRef.current.open)
      dialogRef.current.showModal();
  }

  async function submit(event) {
    event.preventDefault();
    if (reason.trim().length < 10) return;

    setIsSubmitting(true);
    setError("");
    try {
      const response = await apiFetch("/reports", {
        method: "POST",
        body: JSON.stringify({ targetType, targetId, reason: reason.trim() }),
      });
      if (!response.ok)
        throw new Error(
          await apiErrorMessage(response, "Could not submit this report."),
        );
      setIsSubmitted(true);
      setReason("");
      dialogRef.current?.close();
    } catch (requestError) {
      setError(requestError.message || "Could not submit this report.");
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <>
      <button
        type="button"
        onClick={openDialog}
        disabled={isSubmitted}
        aria-label={isSubmitted ? "Report submitted" : "Report"}
        className="inline-flex min-h-10 items-center justify-center gap-2 rounded-xl border border-[#dfe6ef] px-3 text-xs font-bold text-[#526078] hover:border-rose-300 hover:text-rose-600 disabled:cursor-default disabled:opacity-70 dark:border-slate-700 dark:text-slate-300"
      >
        <Flag size={14} />
        {isSubmitted ? "Reported" : "Report"}
      </button>
      {isSubmitted && (
        <p role="status" className="sr-only">
          Report submitted for review.
        </p>
      )}
      <dialog
        ref={dialogRef}
        aria-labelledby={`${id}-title`}
        onCancel={(event) => {
          if (isSubmitting) event.preventDefault();
        }}
        className="fixed inset-0 m-auto max-h-[90vh] w-[min(520px,calc(100%-24px))] rounded-2xl border border-[#e3e8f0] bg-white p-0 text-[#172238] shadow-2xl backdrop:bg-slate-950/60 dark:border-slate-700 dark:bg-slate-900 dark:text-white"
      >
        <form onSubmit={submit} className="space-y-4 p-5">
          <div className="flex items-start justify-between gap-4">
            <div>
              <h2 id={`${id}-title`} className="text-lg font-extrabold">
                Report this {targetType.toLowerCase()}
              </h2>
              <p className="mt-1 text-sm text-[#718097] dark:text-slate-400">
                Tell us why this should be reviewed.
              </p>
            </div>
            <button
              type="button"
              disabled={isSubmitting}
              onClick={() => dialogRef.current?.close()}
              aria-label="Close report dialog"
              className="rounded-lg p-2 text-[#718097] hover:bg-[#f5f7fa] disabled:opacity-50 dark:hover:bg-slate-800"
            >
              <X size={17} />
            </button>
          </div>
          <label className="block text-sm font-semibold text-[#526078] dark:text-slate-300">
            Reason
            <textarea
              required
              minLength="10"
              maxLength="2000"
              rows="5"
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              aria-describedby={error ? `${id}-error ${id}-help` : `${id}-help`}
              className="mt-1 w-full resize-y rounded-xl border border-[#dfe6ef] bg-white px-3 py-2 text-sm outline-none focus:border-[#087cf5] dark:border-slate-700 dark:bg-slate-950 dark:text-white"
            />
            <span
              id={`${id}-help`}
              className="mt-1 block text-xs font-normal text-[#718097] dark:text-slate-400"
            >
              Enter 10–2000 characters.
            </span>
          </label>
          {error && (
            <p
              id={`${id}-error`}
              role="alert"
              className="text-sm text-rose-600 dark:text-rose-300"
            >
              {error}
            </p>
          )}
          <div className="flex justify-end gap-2">
            <button
              type="button"
              disabled={isSubmitting}
              onClick={() => dialogRef.current?.close()}
              className="min-h-10 rounded-xl border border-[#dfe6ef] px-4 text-sm font-bold text-[#526078] disabled:opacity-50 dark:border-slate-700 dark:text-slate-300"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={isSubmitting || reason.trim().length < 10}
              className="inline-flex min-h-10 items-center gap-2 rounded-xl bg-[#087cf5] px-4 text-sm font-bold text-white disabled:cursor-not-allowed disabled:opacity-50"
            >
              {isSubmitting && (
                <LoaderCircle size={15} className="animate-spin" />
              )}
              Submit report
            </button>
          </div>
        </form>
      </dialog>
    </>
  );
}
