#!/usr/bin/env python3
"""Change-aware reuse: only the exact last successful artifact, never recursive historical source or test replay."""
import hashlib,json,sys
import build_27027_incremental as b
R=b.R
b.exact(b.BASE,'27027_BASE_27026_FULL_APP.sha256','actual 27026 authority')
b.exact(R,'27027_BASE_27026_FULL_APP.sha256','actual 27026 live baseline')
b.exact(b.CAND,'27027_EXPECTED_FULL_APP.sha256','frozen 27027 successor')
with b.prior_zip() as z:
 def get(n):return z.read('photon_27026_outputs/'+n)
 mh=b.sha(R/'27027_BASE_27026_FULL_APP.sha256')
 assert get('27026_HOST_TEST_SOURCE_SEAL.txt').decode().strip()==mh
 rec=json.loads(get('27026_CURRENT_SHADER_EXECUTION.json'))
 assert rec['candidate_manifest_sha256']==mh
 assert rec['reused_executables_sha256']==b.sha(R/'27027_REUSED_EXECUTABLES.json')
 if (R/'compile_27026_shaders.sh').is_file():assert rec['compiler_sha256']==b.sha(R/'compile_27026_shaders.sh')
 for name,h in rec['receipts'].items():assert hashlib.sha256(get(name)).hexdigest()==h,name
 assert 'BUILD SUCCESSFUL' in get('27026_gradle_assemble.log').decode(errors='replace')
 print('PASS exact successful 27026 host, shader and Gradle receipts tied to verified source manifest; no historical recursion')
b.exact(b.CAND,'27027_EXPECTED_FULL_APP.sha256','frozen successor unchanged')
