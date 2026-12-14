"""Publish only the radar snapshot, with bounded non-forced race recovery."""
import subprocess

PATH = "data/radar.json"
MAX_ATTEMPTS = 3


def git(*args, check=True, capture=False):
    return subprocess.run(["git", *args], check=check, text=True,
                          stdout=subprocess.PIPE if capture else None)


def rev(ref):
    return git("rev-parse", ref, capture=True).stdout.strip()


def ancestor(a, b):
    result = git("merge-base", "--is-ancestor", a, b, check=False)
    if result.returncode not in (0, 1):
        raise RuntimeError("Cannot establish Git ancestry")
    return result.returncode == 0


def unchanged(a, b):
    result = git("diff", "--quiet", a, b, "--", PATH, check=False)
    if result.returncode not in (0, 1):
        raise RuntimeError("Cannot compare radar snapshots")
    return result.returncode == 0


def publish():
    if git("diff", "--cached", "--quiet", check=False).returncode != 0:
        raise RuntimeError("Unexpected staged changes before publication")
    base = rev("HEAD")
    git("add", "--", PATH)
    if git("diff", "--cached", "--quiet", check=False).returncode == 0:
        print("Radar unchanged; no publication needed")
        return
    git("commit", "-m", "Refresh public radar", "--", PATH)
    for attempt in range(MAX_ATTEMPTS):
        commit = rev("HEAD")
        if git("push", "origin", "HEAD:refs/heads/main", check=False).returncode == 0:
            return
        # A failed response can follow a successful push; inspect the remote.
        git("fetch", "--no-tags", "origin", "refs/heads/main")
        remote = rev("FETCH_HEAD")
        if ancestor(commit, remote):
            return
        if remote == base:
            raise RuntimeError("Push refused without a concurrent main update")
        if not ancestor(base, remote) or not unchanged(base, remote):
            raise RuntimeError("Remote history or radar changed; preserve remote and retry next collection")
        if attempt + 1 == MAX_ATTEMPTS:
            break
        # Reapply only our unpublished snapshot on the new tip. Never force push.
        git("checkout", "--detach", remote)
        git("cherry-pick", commit)
        base = remote
    raise RuntimeError("Concurrent main updates exceeded publication retry limit")


if __name__ == "__main__":
    publish()
