#!/usr/bin/env python3
"""Change-aware reuse: only the exact last successful artifact, never recursive historical source or test replay."""
import hashlib,json,sys
import build_27031_incremental as b
R=b.R
b.exact(b.BASE,'27031_BASE_27030_FULL_APP.sha256','actual 27030 authority')
b.exact(R,'27031_BASE_27030_FULL_APP.sha256','actual 27030 live baseline')
b.exact(b.CAND,'27031_EXPECTED_FULL_APP.sha256','frozen 27031 successor')
with b.prior_zip() as z:
 def get(n):return z.read('photon_27030_outputs/'+n)
 mh=b.sha(R/'27031_BASE_27030_FULL_APP.sha256')
 assert get('27030_HOST_TEST_SOURCE_SEAL.txt').decode().strip()==mh
 rec=json.loads(get('27030_CURRENT_SHADER_EXECUTION.json'))
 assert rec['candidate_manifest_sha256']==mh
 assert rec['reused_executables_sha256']==b.sha(R/'27031_REUSED_EXECUTABLES.json')
 if (R/'compile_27030_shaders.sh').is_file():assert rec['compiler_sha256']==b.sha(R/'compile_27030_shaders.sh')
 for name,h in rec['receipts'].items():assert hashlib.sha256(get(name)).hexdigest()==h,name
 assert 'BUILD SUCCESSFUL' in get('27030_gradle_assemble.log').decode(errors='replace')
 print('PASS exact successful 27030 host, shader and Gradle receipts tied to verified source manifest; no historical recursion')
b.exact(b.CAND,'27031_EXPECTED_FULL_APP.sha256','frozen successor unchanged')
