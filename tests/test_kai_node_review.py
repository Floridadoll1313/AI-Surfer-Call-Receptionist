"""Real loopback-only integration tests using a temporary SQLite store and synthetic data."""
import base64, concurrent.futures, json, os, socket, subprocess, tempfile, threading, time, unittest
from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler
from urllib.request import Request, urlopen
from urllib.error import HTTPError
from pathlib import Path
import shutil
ROOT=Path(__file__).resolve().parents[1]
PASSWORD="synthetic-local-test-password-only"
AUTH="Basic "+base64.b64encode(("owner:"+PASSWORD).encode()).decode()
class Mock(BaseHTTPRequestHandler):
    def log_message(self,*args): pass
    def do_POST(self):
        payload=json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        owner=self.server.owner
        owner.receipts.append((self.headers.get("Idempotency-Key"),payload))
        mode=owner.mode
        if mode=="lost":
            self.connection.shutdown(socket.SHUT_RDWR); self.connection.close(); return
        if mode=="slow": time.sleep(.15)
        self.send_response(503 if mode=="reject" else 200)
        self.end_headers(); self.wfile.write(b"mock")
class KaiNodeReview(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.data=Path(self.temp.name); self.mode="ok"; self.receipts=[]
        self.mock=ThreadingHTTPServer(("127.0.0.1",0),Mock); self.mock.owner=self
        threading.Thread(target=self.mock.serve_forever,daemon=True).start()
        with socket.socket() as s: s.bind(("127.0.0.1",0)); self.port=s.getsockname()[1]
        self.base=f"http://127.0.0.1:{self.port}"; self.child=None
        self.launch()
    def launch(self,demo=False):
        env={"PATH":os.environ["PATH"],"APP_PORT":str(self.port),"RECEPTIONIST_DEMO":"1" if demo else "0",
          "RECEPTIONIST_DATA_DIR":str(self.data),"RECEPTIONIST_PASSWORD":PASSWORD,
          "KAI_REVIEW_WEBHOOK_URL":f"http://127.0.0.1:{self.mock.server_port}/alert"}
        self.child=subprocess.Popen([shutil.which("node"),"server.js"],cwd=ROOT,env=env,stdout=subprocess.DEVNULL,stderr=subprocess.PIPE)
        for _ in range(80):
            if self.child.poll() is not None: raise RuntimeError(self.child.stderr.read().decode())
            try:
                if self.api("/health")[0]==200:return
            except OSError:pass
            time.sleep(.025)
        self.fail("server startup timed out")
    def stop(self):
        if self.child:
            self.child.terminate();self.child.wait(timeout=5);self.child.stderr.close(); self.child=None
    def tearDown(self):
        self.stop(); self.mock.shutdown(); self.mock.server_close(); self.temp.cleanup()
    def api(self,path,data=None,headers=None,auth=True):
        h={"Content-Type":"application/json"}
        if auth:h["Authorization"]=AUTH
        h.update(headers or {})
        req=Request(self.base+path,data=None if data is None else json.dumps(data).encode(),headers=h)
        try:
            with urlopen(req,timeout=5) as r:return r.status,json.loads(r.read())
        except HTTPError as r:
            b=r.read()
            try:return r.code,json.loads(b)
            except ValueError:return r.code,b.decode()
    def simulate(self,key="call-1",question="I would like the $97 AEO Wave Audit. Can you call me back?"):
        status,row=self.api("/api/simulate-call",{"requestId":key,"callerName":"Fictional QA","callerNumber":"+1 202-555-0107","question":question,"durationSeconds":30})
        self.assertEqual(status,200); return row
    def dispatch(self,c):return self.api("/api/escalations/dispatch",{"callId":c["id"]})
    def test_01_normal_start_empty(self): self.assertEqual(self.api("/api/calls")[1],[])
    def test_02_historical_catalog(self):
        c={p["slug"]:p["price"] for p in self.api("/api/products")[1]}
        self.assertEqual((c["ai-opportunity-report"],c["aeo-blueprint"]),(297,497))
    def test_03_current_audit_catalog(self):
        c={p["slug"]:p["price"] for p in self.api("/api/products")[1]}
        self.assertEqual((c["aeo-wave-audit"],c["ai-lead-leak-finder"]),(97,197))
    def test_04_labeled_record(self):
        c=self.simulate();self.assertEqual(c["source"],"simulation");self.assertTrue(c["summary"]);self.assertEqual(c["callerNumber"],"+1 202-555-0107")
        self.assertEqual(len(self.api("/api/calls")[1]),1)
    def test_05_correct_quote(self):
        a=self.simulate()["aiResponse"];self.assertIn("$97",a);self.assertIn("AEO Wave Audit",a);self.assertNotIn("$497",a);self.assertIn("callback",a)
        b=self.simulate("blueprint","What is the AEO Blueprint?")["aiResponse"];self.assertIn("$497",b);self.assertNotIn("$97",b)
    def test_06_separate_returning_interactions(self):
        a=self.simulate();b=self.simulate("call-2","Calling back about the Audit")
        self.assertNotEqual(a["id"],b["id"]); self.assertEqual(len(self.api("/api/calls")[1]),2); self.assertIn("Welcome back!",b["aiResponse"])
    def test_07_failure_visible(self):
        c=self.simulate();self.mode="reject";status,r=self.dispatch(c)
        self.assertEqual(status,502);self.assertFalse(r["success"]);self.assertEqual(r["dispatch"]["webhookStatus"],"HTTP_503")
    def test_08_retry_once_and_persistent_receipt(self):
        c=self.simulate();self.mode="reject";self.dispatch(c)
        self.mode="ok";self.assertEqual(self.dispatch(c)[0],200)
        self.assertTrue(self.dispatch(c)[1]["duplicate"])
        self.stop();self.launch(); self.assertTrue(self.dispatch(c)[1]["duplicate"])
        self.assertEqual(len(self.receipts),2);self.assertEqual(len({x[0] for x in self.receipts}),1)
        self.assertEqual(len(self.api("/api/escalations")[1]),1)
    def test_09_saved_records_survive_restart(self):
        a=self.simulate();b=self.simulate("call-2","Returning call")
        self.api("/api/mark-reviewed",{"id":a["id"]});self.stop(); self.launch()
        rows={r["id"]:r for r in self.api("/api/calls")[1]}
        self.assertEqual(set(rows),{a["id"],b["id"]});self.assertEqual(rows[a["id"]]["status"],"REVIEWED")
    def test_10_demo_seed_and_no_delivery(self):
        self.stop();self.launch(True); rows=self.api("/api/calls")[1]
        self.assertEqual(len(rows),3);self.assertTrue(all(r["source"]=="seeded-demo" for r in rows))
        self.assertEqual(self.dispatch(rows[0])[0],403);self.assertEqual(self.receipts,[])
        self.stop();self.launch(True);self.assertEqual(len(self.api("/api/calls")[1]),3)
    def test_11_demo_separate_db(self):
        c=self.simulate();self.stop();self.launch(True);self.assertNotIn(c["id"],[r["id"] for r in self.api("/api/calls")[1]])
        self.stop();self.launch();self.assertEqual([r["id"] for r in self.api("/api/calls")[1]],[c["id"]])
    def test_12_auth_and_origin(self):
        self.assertEqual(self.api("/api/calls",auth=False)[0],401)
        self.assertEqual(self.api("/api/calls",headers={"Origin":"https://example.invalid"})[0],403)
        self.assertEqual(self.api("/api/calls",headers={"Host":"example.invalid"})[0],403)
    def test_13_no_destination_override(self):
        c=self.simulate()
        self.assertEqual(self.api("/api/escalations/dispatch",{"callId":c["id"],"webhookUrl":"https://example.invalid"})[0],403)
        self.assertEqual(self.api("/api/escalation-config",{"webhookUrl":"https://example.invalid"})[0],403)
        self.assertEqual(self.api("/api/deploy-website",{})[0],403);self.assertEqual(self.receipts,[])
    def test_14_call_retry_idempotency(self):
        a=self.simulate();b=self.simulate();self.assertEqual(a["id"],b["id"]);self.assertEqual(len(self.api("/api/calls")[1]),1)
        self.stop();self.launch();self.assertEqual(self.simulate()["id"],a["id"])
        status,_=self.api("/api/simulate-call",{"requestId":"call-1","question":"different"})
        self.assertEqual(status,400)
        self.assertEqual(self.api("/api/simulate-call",{"question":"missing key"})[0],400)
    def test_15_concurrent_dispatch(self):
        c=self.simulate();self.mode="slow"
        with concurrent.futures.ThreadPoolExecutor(6) as pool: statuses=list(pool.map(lambda _: self.dispatch(c)[0],range(8)))
        self.assertIn(200,statuses);self.assertTrue(all(s in (200,409) for s in statuses));self.assertEqual(len(self.receipts),1)
    def test_16_unknown_outcome_never_replays(self):
        c=self.simulate();self.mode="lost";status,r=self.dispatch(c);self.assertEqual(status,409);self.assertIn("UNKNOWN",r["dispatch"]["webhookStatus"])
        self.mode="ok";self.stop();self.launch();self.assertEqual(self.dispatch(c)[0],409);self.assertEqual(len(self.receipts),1)
    def test_17_private_store(self):
        self.simulate();self.assertEqual((self.data/"review.sqlite").stat().st_mode & 0o777,0o600)
        self.assertFalse(self.data.stat().st_mode & 0o077)
    def test_18_demo_simulations_never_deliver(self):
        self.stop();self.launch(True);c=self.simulate();self.assertEqual(self.dispatch(c)[0],403);self.assertEqual(self.receipts,[])
    def test_19_reject_external_hook_at_startup(self):
        env={"PATH":os.environ["PATH"],"RECEPTIONIST_PASSWORD":PASSWORD,"RECEPTIONIST_DATA_DIR":str(self.data),"KAI_REVIEW_WEBHOOK_URL":"https://example.invalid"}
        r=subprocess.run([shutil.which("node"),"server.js"],cwd=ROOT,env=env,capture_output=True,timeout=3)
        self.assertNotEqual(r.returncode,0);self.assertIn(b"Only an explicit loopback mock webhook",r.stderr)
    def test_20_reject_missing_review_password(self):
        r=subprocess.run([shutil.which("node"),"server.js"],cwd=ROOT,env={"PATH":os.environ["PATH"]},capture_output=True,timeout=3)
        self.assertNotEqual(r.returncode,0);self.assertIn(b"owner-only local review password",r.stderr)
    def test_21_ambiguous_quote_does_not_confuse_audit_and_blueprint(self):
        a=self.simulate("other-audit","AEO audit please")["aiResponse"]
        self.assertIn("AEO Wave Audit",a);self.assertIn("$97",a);self.assertNotIn("$497",a)
if __name__=="__main__":unittest.main(verbosity=2)
