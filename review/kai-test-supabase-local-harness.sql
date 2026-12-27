-- Run ONLY with psql connected to a fresh disposable LOCAL PostgreSQL database.
-- This harness intentionally refuses a non-local TCP connection or existing schemas/tables.
\set ON_ERROR_STOP on
DO $$ BEGIN
 IF inet_server_addr() IS NOT NULL OR to_regclass('public.calls') IS NOT NULL
    OR EXISTS (SELECT 1 FROM pg_namespace WHERE nspname IN ('auth','kai_private'))
    OR EXISTS (SELECT 1 FROM pg_roles WHERE rolname IN ('anon','authenticated'))
 THEN RAISE EXCEPTION 'Expected fresh disposable local database and cluster via Unix socket'; END IF;
END $$;
CREATE ROLE anon NOLOGIN;
CREATE ROLE authenticated NOLOGIN;
CREATE SCHEMA auth;
CREATE TABLE auth.users(id uuid PRIMARY KEY);
CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS
$$ SELECT nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$;
GRANT USAGE ON SCHEMA auth TO anon,authenticated;
GRANT EXECUTE ON FUNCTION auth.uid() TO anon,authenticated;
CREATE TABLE public.calls(
  id bigserial PRIMARY KEY, caller_number text NOT NULL,
  caller_name text NOT NULL, customer_question text NOT NULL, ai_response text NOT NULL);
CREATE TABLE public.wave_audit_leads(id uuid PRIMARY KEY, contact_email text NOT NULL);
ALTER TABLE public.calls ENABLE ROW LEVEL SECURITY;
CREATE POLICY "anonymous ping sees no records" ON public.calls FOR SELECT TO anon USING (false);
INSERT INTO auth.users VALUES ('11111111-1111-4111-a111-111111111111'),('22222222-2222-4222-a222-222222222222');
INSERT INTO public.calls(caller_number,caller_name,customer_question,ai_response)
VALUES ('fictional_legacy','Legacy row','old inquiry','old answer');
SET kai.review_target = 'pdbpmnnjhzrfezfmvami';
\ir kai-test-supabase-proposed.sql
-- Local fictional enrollment (no hosted user ID).
INSERT INTO kai_private.allowed_testers VALUES ('11111111-1111-4111-a111-111111111111');
SET ROLE anon;
DO $$ BEGIN
 BEGIN
   PERFORM 1 FROM public.calls; RAISE EXCEPTION 'anonymous read unexpectedly permitted';
 EXCEPTION WHEN insufficient_privilege THEN NULL; END;
 BEGIN
   PERFORM public.kai_verify_test_owner(); RAISE EXCEPTION 'anonymous owner RPC unexpectedly permitted';
 EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;
RESET ROLE;
SET ROLE authenticated;
SET request.jwt.claim.sub = '22222222-2222-4222-a222-222222222222';
DO $$ BEGIN
 IF public.kai_verify_test_owner() OR EXISTS(SELECT 1 FROM public.calls) THEN RAISE EXCEPTION 'non-owner read'; END IF;
 BEGIN
   INSERT INTO public.calls(caller_number,caller_name,customer_question,ai_response,event_id,source)
   VALUES ('+1 202-555-0107','Fictional','audit','97','33333333-3333-4333-a333-333333333333','owner-test');
   RAISE EXCEPTION 'non-owner insert unexpectedly permitted';
 EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;
SET request.jwt.claim.sub = '11111111-1111-4111-a111-111111111111';
DO $$ BEGIN
 IF NOT public.kai_verify_test_owner() THEN RAISE EXCEPTION 'owner not recognized'; END IF;
 IF EXISTS(SELECT 1 FROM public.calls) THEN RAISE EXCEPTION 'legacy fixture visible'; END IF;
END $$;
INSERT INTO public.calls(caller_number,caller_name,customer_question,ai_response,event_id,source)
VALUES ('+1 202-555-0107','Fictional','audit','97','33333333-3333-4333-a333-333333333333','owner-test')
ON CONFLICT(event_id) DO UPDATE SET ai_response=excluded.ai_response;
INSERT INTO public.calls(caller_number,caller_name,customer_question,ai_response,event_id,source)
VALUES ('+1 202-555-0107','Fictional','audit','97','33333333-3333-4333-a333-333333333333','owner-test')
ON CONFLICT(event_id) DO UPDATE SET ai_response=excluded.ai_response;
INSERT INTO public.wave_audit_leads VALUES ('44444444-4444-4444-a444-444444444444','fictional@example.invalid')
ON CONFLICT(id) DO UPDATE SET contact_email=excluded.contact_email;
INSERT INTO public.wave_audit_leads VALUES ('44444444-4444-4444-a444-444444444444','fictional@example.invalid')
ON CONFLICT(id) DO UPDATE SET contact_email=excluded.contact_email;
DO $$ BEGIN
 IF (SELECT count(*) FROM public.calls) <> 1 OR (SELECT count(*) FROM public.wave_audit_leads) <> 1
 THEN RAISE EXCEPTION 'retry did not deduplicate'; END IF;
 BEGIN
  INSERT INTO public.calls(caller_number,caller_name,customer_question,ai_response,event_id,source)
  VALUES ('unapproved','Fictional','audit','97','55555555-5555-4555-a555-555555555555','owner-test');
  RAISE EXCEPTION 'unapproved test number unexpectedly permitted';
 EXCEPTION WHEN insufficient_privilege THEN NULL; END;
 BEGIN
  DELETE FROM public.calls; RAISE EXCEPTION 'delete unexpectedly permitted';
 EXCEPTION WHEN insufficient_privilege THEN NULL; END;
END $$;
RESET ROLE;
SELECT 'Local PostgreSQL acceptance harness passed' AS result;
