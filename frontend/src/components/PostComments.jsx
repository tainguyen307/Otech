import {
  Check,
  CornerDownRight,
  EyeOff,
  LoaderCircle,
  MessageCircle,
  Pencil,
  Send,
  UserRound,
  X,
} from "lucide-react";
import { useEffect, useMemo, useState } from "react";
import { apiErrorMessage, apiFetch } from "../lib/api";

function buildThreads(comments) {
  const nodes = new Map();
  const roots = [];

  comments.forEach((comment) => {
    if (comment) nodes.set(comment.id, { ...comment, replies: [] });
  });

  comments.forEach((comment) => {
    if (!comment) return;
    const node = nodes.get(comment.id);
    const parent = comment.parentCommentId
      ? nodes.get(comment.parentCommentId)
      : null;
    if (parent) parent.replies.push(node);
    else roots.push(node);
  });
  return roots;
}

function CommentThread({
  comment,
  depth,
  onReply,
  user,
  postId,
  onCommentUpdated,
  onCommentHidden,
  onCommentCountChange,
  onError,
}) {
  const [isEditing, setIsEditing] = useState(false);
  const [editContent, setEditContent] = useState(comment.content);
  const [isUpdating, setIsUpdating] = useState(false);
  const [isHiding, setIsHiding] = useState(false);
  const isOwner = Boolean(
    user?.id &&
    comment.authorId &&
    String(user.id) === String(comment.authorId),
  );

  async function saveEdit(event) {
    event.preventDefault();
    if (!editContent.trim()) return;

    setIsUpdating(true);
    onError("");
    try {
      const response = await apiFetch(
        `/posts/${postId}/comments/${comment.id}`,
        {
          method: "PUT",
          body: JSON.stringify({
            content: editContent.trim(),
            parentCommentId: comment.parentCommentId || null,
          }),
        },
      );
      if (!response.ok)
        throw new Error(
          await apiErrorMessage(response, "Could not update your comment."),
        );
      const updatedComment = await response.json();
      onCommentUpdated(updatedComment);
      setIsEditing(false);
    } catch (requestError) {
      onError(requestError.message || "Could not update your comment.");
    } finally {
      setIsUpdating(false);
    }
  }

  async function hideComment() {
    if (!window.confirm("Hide this comment?")) return;

    setIsHiding(true);
    onError("");
    try {
      const response = await apiFetch(
        `/posts/${postId}/comments/${comment.id}`,
        { method: "DELETE" },
      );
      if (!response.ok)
        throw new Error(
          await apiErrorMessage(response, "Could not hide your comment."),
        );
      const interactions = await response.json();
      onCommentHidden(comment.id);
      onCommentCountChange(interactions.comments);
    } catch (requestError) {
      onError(requestError.message || "Could not hide your comment.");
    } finally {
      setIsHiding(false);
    }
  }

  return (
    <li className="space-y-2">
      {comment.hidden ? (
        <div className="rounded-xl bg-[#f5f7fa] px-3 py-2 dark:bg-slate-800">
          <p className="py-1 text-sm italic text-[#718097] dark:text-slate-400">
            This comment was hidden.
          </p>
        </div>
      ) : (
        <div className="flex items-start gap-2.5">
          <div className="flex h-8 w-8 shrink-0 items-center justify-center overflow-hidden rounded-full bg-[#eaf3ff] text-[#087cf5] dark:bg-slate-800">
            {comment.authorAvatar ? (
              <img
                src={comment.authorAvatar}
                alt=""
                className="h-full w-full object-cover"
              />
            ) : (
              <UserRound size={16} />
            )}
          </div>
          <div className="min-w-0 flex-1 rounded-xl bg-[#f5f7fa] px-3 py-2 dark:bg-slate-800">
            <p className="text-xs font-extrabold text-[#172238] dark:text-slate-100">
              {comment.authorName}
            </p>
            {isEditing ? (
              <form onSubmit={saveEdit} className="mt-2 space-y-2">
                <textarea
                  rows="2"
                  maxLength="2000"
                  value={editContent}
                  onChange={(event) => setEditContent(event.target.value)}
                  aria-label="Edit comment"
                  className="w-full resize-y rounded-lg border border-[#dfe6ef] bg-white px-3 py-2 text-sm outline-none focus:border-[#087cf5] dark:border-slate-700 dark:bg-slate-950 dark:text-white"
                />
                <div className="flex items-center justify-end gap-1">
                  <button
                    type="button"
                    onClick={() => {
                      setEditContent(comment.content);
                      setIsEditing(false);
                    }}
                    disabled={isUpdating}
                    aria-label="Cancel editing comment"
                    className="inline-flex h-8 items-center gap-1 rounded-lg px-2 text-xs font-bold text-[#718097] hover:bg-white disabled:opacity-50 dark:hover:bg-slate-900"
                  >
                    <X size={14} /> Cancel
                  </button>
                  <button
                    type="submit"
                    disabled={isUpdating || !editContent.trim()}
                    aria-label="Save comment"
                    className="inline-flex h-8 items-center gap-1 rounded-lg bg-[#087cf5] px-2 text-xs font-bold text-white hover:bg-[#006cdf] disabled:cursor-not-allowed disabled:opacity-50"
                  >
                    {isUpdating ? (
                      <LoaderCircle size={14} className="animate-spin" />
                    ) : (
                      <Check size={14} />
                    )}{" "}
                    Save
                  </button>
                </div>
              </form>
            ) : (
              <>
                <p className="mt-1 whitespace-pre-wrap wrap-break-word text-sm text-[#526078] dark:text-slate-300">
                  {comment.content}
                </p>
                <div className="mt-2 flex items-center gap-3">
                  <button
                    type="button"
                    onClick={() => onReply(comment)}
                    className="text-xs font-bold text-[#087cf5] hover:underline"
                  >
                    Reply
                  </button>
                  {isOwner && (
                    <button
                      type="button"
                      onClick={() => {
                        setEditContent(comment.content);
                        setIsEditing(true);
                      }}
                      aria-label="Edit comment"
                      className="inline-flex items-center gap-1 text-xs font-bold text-[#718097] hover:text-[#087cf5]"
                    >
                      <Pencil size={13} /> Edit
                    </button>
                  )}
                  {isOwner && (
                    <button
                      type="button"
                      onClick={hideComment}
                      disabled={isHiding}
                      aria-label="Hide comment"
                      className="inline-flex items-center gap-1 text-xs font-bold text-[#718097] hover:text-rose-600 disabled:cursor-wait disabled:opacity-50"
                    >
                      <EyeOff size={13} /> {isHiding ? "Hiding..." : "Hide"}
                    </button>
                  )}
                </div>
              </>
            )}
          </div>
        </div>
      )}

      {comment.replies.length > 0 && (
        <ul
          className={`space-y-3 border-l border-[#dfe6ef] pl-3 dark:border-slate-700 ${depth < 3 ? "ml-5" : "ml-3"}`}
        >
          {comment.replies.map((reply) => (
            <CommentThread
              key={reply.id}
              comment={reply}
              depth={depth + 1}
              onReply={onReply}
              user={user}
              postId={postId}
              onCommentUpdated={onCommentUpdated}
              onCommentHidden={onCommentHidden}
              onCommentCountChange={onCommentCountChange}
              onError={onError}
            />
          ))}
        </ul>
      )}
    </li>
  );
}

export default function PostComments({
  postId,
  user,
  onAuth,
  onCommentCountChange,
}) {
  const [comments, setComments] = useState([]);
  const [content, setContent] = useState("");
  const [replyTo, setReplyTo] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState("");
  const threads = useMemo(() => buildThreads(comments), [comments]);

  function updateComment(updatedComment) {
    setComments((current) =>
      current.map((comment) =>
        comment?.id === updatedComment.id ? updatedComment : comment,
      ),
    );
  }

  function hideComment(commentId) {
    setComments((current) =>
      current.map((comment) =>
        comment?.id === commentId ? { ...comment, hidden: true } : comment,
      ),
    );

    setReplyTo((current) => (current?.id === commentId ? null : current));
  }

  useEffect(() => {
    let active = true;
    apiFetch(`/posts/${postId}/comments`)
      .then(async (response) => {
        if (!response.ok)
          throw new Error(
            await apiErrorMessage(response, "Could not load comments."),
          );
        return response.json();
      })
      .then((body) => {
        if (active) setComments(Array.isArray(body) ? body : []);
      })
      .catch((requestError) => {
        if (active)
          setError(requestError.message || "Could not load comments.");
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });
    return () => {
      active = false;
    };
  }, [postId]);

  async function submit(event) {
    event.preventDefault();
    if (!user) {
      onAuth();
      return;
    }
    if (!content.trim()) return;

    setError("");
    setIsSubmitting(true);
    try {
      const response = await apiFetch(`/posts/${postId}/comments`, {
        method: "POST",
        body: JSON.stringify({
          content: content.trim(),
          parentCommentId: replyTo?.id || null,
        }),
      });
      if (!response.ok)
        throw new Error(
          await apiErrorMessage(response, "Could not publish your comment."),
        );
      const comment = await response.json();
      setComments((current) => [...current, comment]);
      setContent("");
      setReplyTo(null);
      const interactionResponse = await apiFetch(
        `/posts/${postId}/interactions`,
      );
      const interactions = await interactionResponse.json();
      onCommentCountChange(interactions.comments);
    } catch (requestError) {
      setError(requestError.message || "Could not publish your comment.");
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <section
      aria-label="Post comments"
      className="border-t border-[#edf0f4] px-5 py-4 dark:border-slate-800"
    >
      <div className="mb-4 flex items-center gap-2 text-sm font-bold text-[#526078] dark:text-slate-300">
        <MessageCircle size={16} /> Comments
      </div>
      {isLoading && (
        <div className="flex items-center gap-2 py-3 text-sm text-[#718097]">
          <LoaderCircle size={16} className="animate-spin" /> Loading
          comments...
        </div>
      )}
      {!isLoading && threads.length === 0 && (
        <p className="py-2 text-sm text-[#718097] dark:text-slate-400">
          No comments yet. Start the conversation.
        </p>
      )}
      {!isLoading && threads.length > 0 && (
        <ul className="mb-4 space-y-4">
          {threads.map((comment) => (
            <CommentThread
              key={comment.id}
              comment={comment}
              depth={0}
              onReply={setReplyTo}
              user={user}
              postId={postId}
              onCommentUpdated={updateComment}
              onCommentHidden={hideComment}
              onCommentCountChange={onCommentCountChange}
              onError={setError}
            />
          ))}
        </ul>
      )}
      {error && (
        <p
          role="alert"
          className="mb-3 text-sm text-rose-600 dark:text-rose-300"
        >
          {error}
        </p>
      )}
      {replyTo && (
        <div className="mb-2 flex items-center gap-2 text-xs text-[#718097]">
          <CornerDownRight size={14} /> Replying to {replyTo.authorName}
          <button
            type="button"
            onClick={() => setReplyTo(null)}
            aria-label="Cancel reply"
            className="rounded p-1 hover:bg-[#f5f7fa] dark:hover:bg-slate-800"
          >
            <X size={13} />
          </button>
        </div>
      )}
      <form onSubmit={submit} className="flex items-end gap-2">
        <textarea
          rows="1"
          maxLength="2000"
          value={content}
          onChange={(event) => setContent(event.target.value)}
          onFocus={() => {
            if (!user) onAuth();
          }}
          placeholder={
            replyTo
              ? `Reply to ${replyTo.authorName}...`
              : user
                ? "Write a comment..."
                : "Sign in to join the conversation"
          }
          className="min-h-10 flex-1 resize-y rounded-xl border border-[#dfe6ef] bg-white px-3 py-2 text-sm outline-none focus:border-[#087cf5] dark:border-slate-700 dark:bg-slate-950 dark:text-white"
        />
        <button
          type="submit"
          disabled={isSubmitting || !content.trim()}
          aria-label={replyTo ? "Send reply" : "Send comment"}
          className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-[#087cf5] text-white hover:bg-[#006cdf] disabled:cursor-not-allowed disabled:opacity-50"
        >
          {isSubmitting ? (
            <LoaderCircle size={16} className="animate-spin" />
          ) : (
            <Send size={15} />
          )}
        </button>
      </form>
    </section>
  );
}
