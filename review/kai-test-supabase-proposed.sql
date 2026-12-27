-- REVIEW ONLY. Apply solely to the verified kai-receptionist-test project after separate approval.
-- No user IDs or secrets are embedded. Default posture: no owner is allowed until explicitly enrolled.
BEGIN;
DO $$ BEGIN
 IF current_setting('kai.review_target', true) IS DISTINCT FROM 'pdbpmnnjhzrfezfmvami'
 THEN RAISE EXCEPTION 'Unconfirmed test project; migration refused'; END IF;
END $$;
CREATE SCHEMA kai_private;
REVOKE ALL ON SCHEMA kai_private FROM PUBLIC, anon, authenticated;
CREATE TABLE kai_private.allowed_testers (
  user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE
);
REVOKE ALL ON kai_private.allowed_testers FROM PUBLIC, anon, authenticated;
CREATE FUNCTION kai_private.is_test_owner()
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path = ''
AS $$ SELECT auth.uid() IS NOT NULL AND EXISTS
  (SELECT 1 FROM kai_private.allowed_testers t WHERE t.user_id = auth.uid()) $$;
REVOKE ALL ON FUNCTION kai_private.is_test_owner() FROM PUBLIC, anon;
GRANT USAGE ON SCHEMA kai_private TO authenticated;
GRANT EXECUTE ON FUNCTION kai_private.is_test_owner() TO authenticated;
CREATE FUNCTION public.kai_verify_test_owner()
RETURNS boolean LANGUAGE sql STABLE SECURITY INVOKER SET search_path = ''
AS $$ SELECT kai_private.is_test_owner() $$;
REVOKE ALL ON FUNCTION public.kai_verify_test_owner() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.kai_verify_test_owner() TO authenticated;
ALTER TABLE public.calls ADD COLUMN event_id uuid;
ALTER TABLE public.calls ADD COLUMN source text NOT NULL DEFAULT 'legacy-unverified';
UPDATE public.calls SET event_id=gen_random_uuid() WHERE event_id IS NULL;
ALTER TABLE public.calls ALTER COLUMN event_id SET NOT NULL;
CREATE UNIQUE INDEX kai_calls_event_id_unique ON public.calls(event_id);
ALTER TABLE public.calls ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.wave_audit_leads ENABLE ROW LEVEL SECURITY;
-- Reject rather than overwrite unknown policies: approve an explicit review first if present.
DO $$ BEGIN
 IF EXISTS (SELECT 1 FROM pg_policies WHERE schemaname='public' AND tablename IN ('calls','wave_audit_leads')
   AND NOT (tablename='calls' AND policyname='anonymous ping sees no records'))
 THEN RAISE EXCEPTION 'Unexpected policies; stop for owner review'; END IF;
END $$;
DROP POLICY IF EXISTS "anonymous ping sees no records" ON public.calls;
REVOKE ALL ON public.calls, public.wave_audit_leads FROM PUBLIC, anon, authenticated;
GRANT SELECT,INSERT,UPDATE ON public.calls, public.wave_audit_leads TO authenticated;
REVOKE ALL ON SEQUENCE public.calls_id_seq FROM PUBLIC, anon, authenticated;
GRANT USAGE ON SEQUENCE public.calls_id_seq TO authenticated;
-- "source" is a test label, not authorization: owner allowlist is independently required.
CREATE POLICY kai_call_owner_select ON public.calls FOR SELECT TO authenticated
 USING (kai_private.is_test_owner() AND source='owner-test' AND caller_number ~ '^\+1 202-555-01[0-9]{2}$');
CREATE POLICY kai_call_owner_insert ON public.calls FOR INSERT TO authenticated
 WITH CHECK (kai_private.is_test_owner() AND source='owner-test' AND caller_number ~ '^\+1 202-555-01[0-9]{2}$');
CREATE POLICY kai_call_owner_update ON public.calls FOR UPDATE TO authenticated
 USING (kai_private.is_test_owner() AND source='owner-test' AND caller_number ~ '^\+1 202-555-01[0-9]{2}$')
 WITH CHECK (kai_private.is_test_owner() AND source='owner-test' AND caller_number ~ '^\+1 202-555-01[0-9]{2}$');
CREATE POLICY kai_lead_owner_select ON public.wave_audit_leads FOR SELECT TO authenticated
 USING (kai_private.is_test_owner() AND lower(contact_email) LIKE '%@example.invalid');
CREATE POLICY kai_lead_owner_insert ON public.wave_audit_leads FOR INSERT TO authenticated
 WITH CHECK (kai_private.is_test_owner() AND lower(contact_email) LIKE '%@example.invalid');
CREATE POLICY kai_lead_owner_update ON public.wave_audit_leads FOR UPDATE TO authenticated
 USING (kai_private.is_test_owner() AND lower(contact_email) LIKE '%@example.invalid')
 WITH CHECK (kai_private.is_test_owner() AND lower(contact_email) LIKE '%@example.invalid');
COMMIT;
-- Separate owner-approved enrollment: verify auth.users UUID with the owner before any insert.
-- No DELETE policies. Do not use service-role keys in the Android app.
