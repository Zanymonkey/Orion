/* Per-user macOS Keychain bridge. No command to print, export or pass a secret to a caller.
 * Only the fixed, measured local relay can request one password on its private socketpair. */
#include <Security/Security.h>
#include <CommonCrypto/CommonDigest.h>
#include <sys/socket.h>
#include <sys/wait.h>
#include <sys/stat.h>
#include <sys/resource.h>
#include <spawn.h>
#include <fcntl.h>
#include <stdio.h>
#include <unistd.h>
#include <signal.h>
#include <string.h>
#include <stdlib.h>
#include "settings.h"

static int pinned(const char *path, const char *sha) {
    unsigned char buf[16384], sum[CC_SHA256_DIGEST_LENGTH];
    char hex[65];
    struct stat s;
    ssize_t n;
    int fd = open(path, O_RDONLY | O_NOFOLLOW);
    if (fd < 0 || fstat(fd, &s) || !S_ISREG(s.st_mode) || s.st_uid != getuid() || (s.st_mode & 0022)) return 0;
    CC_SHA256_CTX c;
    CC_SHA256_Init(&c);
    while ((n = read(fd, buf, sizeof(buf))) > 0) CC_SHA256_Update(&c, buf, (CC_LONG)n);
    close(fd);
    if (n < 0) return 0;
    CC_SHA256_Final(sum, &c);
    for (int i=0; i<32; ++i) snprintf(hex + i*2, 3, "%02x", sum[i]);
    return !strcmp(hex,sha);
}

static int remember(void) {
    char input[4096] = {0};
    if (!fgets(input, sizeof(input), stdin)) return 2;
    size_t n = strlen(input);
    if (n < 2 || input[n-1] != '\n') return 2;
    OSStatus rc = SecKeychainAddGenericPassword(NULL, strlen(SERVICE), SERVICE, 5, "orion",
                                                (UInt32)(n-1), input, NULL);
    memset_s(input, sizeof(input), 0, sizeof(input));
    return rc == errSecSuccess ? 0 : 3;
}

static int forget(void) {
    SecKeychainItemRef item = NULL;
    OSStatus rc = SecKeychainFindGenericPassword(NULL, strlen(SERVICE), SERVICE, 5, "orion",
                                                  NULL,NULL,&item);
    if (rc == errSecItemNotFound) return 0;
    if (rc || !item) return 3;
    rc = SecKeychainItemDelete(item);
    CFRelease(item);
    return rc ? 3 : 0;
}

static int relay(void) {
    if (chdir(LOCAL)) return 4;
    for (size_t i=0; files[i].path; ++i) if (!pinned(files[i].path, files[i].sha)) return 5;
    int pair[2];
    if (socketpair(AF_UNIX, SOCK_STREAM, 0, pair) || pair[0] <= 2 || pair[1] <= 2) return 6;
    posix_spawn_file_actions_t actions;
    if (posix_spawn_file_actions_init(&actions) ||
        posix_spawn_file_actions_adddup2(&actions, pair[1], STDIN_FILENO) ||
        posix_spawn_file_actions_addclose(&actions, pair[0]) ||
        posix_spawn_file_actions_addclose(&actions, pair[1])) return 6;
    char *args[] = {PYTHON, "-I", "-B", "-S", LOCAL "/relay.py", NULL};
    char *env[] = {"PATH=/usr/bin:/bin:/usr/sbin:/sbin", "HOME=" USER_HOME, "LC_ALL=en_US.UTF-8", NULL};
    pid_t pid;
    if (posix_spawn(&pid, PYTHON, &actions, NULL, args, env)) return 7;
    posix_spawn_file_actions_destroy(&actions);
    close(pair[1]);
    signal(SIGPIPE, SIG_IGN);
    char request = 0;
    if (read(pair[0], &request, 1) == 1 && request == 'K') {
        UInt32 n = 0;
        void *secret = NULL;
        SecKeychainSetUserInteractionAllowed(false);
        if (!SecKeychainFindGenericPassword(NULL, strlen(SERVICE), SERVICE, 5, "orion",
                                             &n, &secret, NULL)) {
            if (n > 0 && n < 4095 && write(pair[0],secret,n) == n) (void)write(pair[0],"\n",1);
            if (secret) {
                memset_s(secret,n,0,n);
                SecKeychainItemFreeContent(NULL,secret);
            }
        }
    }
    close(pair[0]);
    int status;
    if (waitpid(pid, &status, 0) != pid || !WIFEXITED(status)) return 8;
    return WEXITSTATUS(status);
}

int main(int argc, char **argv) {
    struct rlimit zero = {0,0};
    if (setrlimit(RLIMIT_CORE,&zero) || !getuid() || getuid()!=geteuid()) return 1;
    umask(0077);
    if (argc==2 && !strcmp(argv[1],"store")) return remember();
    if (argc==2 && !strcmp(argv[1],"forget")) return forget();
    if (argc==1) return relay();
    return 2;
}
