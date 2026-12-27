"""Host checks: execute exact Android Room migration SQL on SQLite, and inspect proposed cloud SQL/client contracts.
These are NOT Android JVM, PostgreSQL, or hosted RLS tests.
"""
from pathlib import Path
import re, sqlite3, unittest, uuid
ROOT=Path(__file__).resolve().parents[1]
APP=ROOT/'app/src/main/java/com/example'
def src(path): return (APP/path).read_text()
MIGRATION=src('data/local/AppDatabase.kt')
DAO=src('data/local/AppDao.kt')
SQL=(ROOT/'review/kai-test-supabase-proposed.sql').read_text()
CLIENT=src('integrations/SupabaseClient.kt')
class ReviewContracts(unittest.TestCase):
    def db(self):
        d=sqlite3.connect(':memory:')
        d.executescript("""CREATE TABLE calls(id INTEGER PRIMARY KEY, callerNumber TEXT, summary TEXT, status TEXT, escalationDeadline INTEGER, isEscalated INTEGER, supabaseSynced INTEGER, timestamp INTEGER DEFAULT 1);
        INSERT INTO calls VALUES (11,'5550100','ordinary inquiry','PENDING_REVIEW',1,0,0,1);
        INSERT INTO calls VALUES (12,'5550101','fixture','PENDING_REVIEW',1,0,0,1);""")
        sql=re.findall(r'db.execSQL\("([^"]+)"\)',MIGRATION)
        self.assertEqual(len(sql),7)
        for stmt in sql:d.execute(stmt)
        return d
    def test_exact_room_sql_preserves_history_and_quarantines(self):
        d=self.db(); rows=d.execute("SELECT id,summary,source,eventId FROM calls ORDER BY id").fetchall()
        self.assertEqual([r[:3] for r in rows],[(11,'ordinary inquiry','legacy-unverified'),(12,'fixture','legacy-unverified')])
        self.assertEqual(len({uuid.UUID(r[3]) for r in rows}),2)
        self.assertIn('CREATE UNIQUE INDEX',MIGRATION)
    def test_exact_dao_queries_exclude_legacy_and_simulation(self):
        d=self.db()
        d.execute("INSERT INTO calls(id,callerNumber,summary,status,escalationDeadline,isEscalated,supabaseSynced,receivingLine,source,eventId) VALUES(13,'5550102','simulation','PENDING_REVIEW',1,0,0,'PHONE_1','simulation','sim-13')")
        d.execute("INSERT INTO calls(id,callerNumber,summary,status,escalationDeadline,isEscalated,supabaseSynced,receivingLine,source,eventId) VALUES(14,'5550103','test','PENDING_REVIEW',1,0,0,'PHONE_1','owner-test','test-14')")
        sync=re.search(r'@Query\("([^"]+)"\)\s+suspend fun getUnsyncedCalls',DAO).group(1)
        overdue=re.search(r'@Query\("([^"]+)"\)\s+suspend fun getCallsNeedingEscalation',DAO).group(1)
        self.assertEqual([r[0] for r in d.execute(sync)],[14]);self.assertEqual([r[0] for r in d.execute(overdue,{"currentTime":2})],[14])
    def test_exact_sql_claim_is_once_only(self):
        d=self.db()
        d.execute("UPDATE calls SET source='owner-test' WHERE id=11")
        claim=re.search(r'@Query\("([^"]+)"\)\s+suspend fun claimReviewWebhook',DAO).group(1)
        self.assertEqual(d.execute(claim,{"id":12}).rowcount,0)
        self.assertEqual(d.execute(claim,{"id":11}).rowcount,1)
        self.assertEqual(d.execute(claim,{"id":11}).rowcount,0)
        d.execute("UPDATE calls SET webhookState='unknown_reconcile' WHERE id=11")
        self.assertEqual(d.execute(claim,{"id":11}).rowcount,0)
    def test_cloud_sql_scope_and_owner_only_contract(self):
        self.assertIn("current_setting('kai.review_target', true)",SQL)
        self.assertIn("auth.uid() IS NOT NULL",SQL)
        self.assertIn("kai_private.allowed_testers",SQL)
        self.assertIn("REVOKE ALL ON public.calls, public.wave_audit_leads FROM PUBLIC, anon, authenticated",SQL)
        self.assertIn("UNIQUE INDEX kai_calls_event_id_unique",SQL)
        self.assertEqual(SQL.count("CREATE POLICY kai_"),6)
        self.assertNotRegex(SQL,r'CREATE POLICY[^;]*FOR DELETE')
        self.assertNotIn("INSERT INTO kai_private.allowed_testers",SQL)
    def test_client_is_pinned_and_test_only(self):
        self.assertIn("KaiTestSession.PROJECT",CLIENT)
        self.assertEqual(CLIENT.count('bearer = requireVerifiedOwner(api, config)'),4)
        self.assertIn('verification.body() != true',CLIENT)
        self.assertIn('public.kai_verify_test_owner()',SQL)
        self.assertIn('onConflict: String = "event_id"',CLIENT)
        self.assertIn('resolution=merge-duplicates',CLIENT)
        self.assertIn('call.source != "owner-test"',CLIENT)
        self.assertIn('.followRedirects(false)',CLIENT)
        self.assertIn('.retryOnConnectionFailure(false)',CLIENT)
        self.assertIn('autoSyncCalls: Boolean = false',src('integrations/IntegrationsData.kt'))
    def test_review_record_and_alert_quarantine(self):
        repo=src('data/AppRepository.kt'); vm=src('ui/OceanSurferViewModel.kt'); session=src('integrations/KaiTestSession.kt')
        self.assertIn('insertReviewEvent',repo);self.assertIn('local.eventId == remote.eventId',repo)
        self.assertIn('source = "simulation"',vm);self.assertIn('[SIMULATION]',vm)
        self.assertIn('if (call.source != "live")',vm)
        self.assertIn('c.optString("role") == "authenticated"',session)
        self.assertIn('c.optString("iss") == "$PROJECT/auth/v1"',session)
        self.assertIn('private var active: Session? = null',session)
if __name__=="__main__":unittest.main()
