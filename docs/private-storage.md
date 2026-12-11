# Private storage
Candidate: Supabase, subject to current free-tier quotas and terms. No project provisioned yet.
Apply migration 001 only to a dedicated project. Disable open signup after creating the owner account. Never publish service-role keys, passwords, financial records or access tokens. The browser may use only the public publishable key and authenticated user token. Row-level security is access control, not end-to-end encryption.
Before connecting real data, test with two distinct users: anonymous access denied; each can create/read/update/delete own records; cross-user reads return no records; cross-user insert/update denied. Test logout, token expiry, backup and recovery. No real data before successful tests.
Provider datasets require separate authorization; this migration is for personal records, not unrestricted market-data storage. Private scheduled ingestion needs a separately authorized worker and credentials. Free-tier availability and uptime are not guaranteed.
