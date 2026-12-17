"""Lossless transport for the original V5 full-index Git patches."""
import gzip,hashlib,pathlib
CHUNKS={'27079_PATCH_DATA_01.bin': '4459fe7e5e361ba19f6d04e026b3f2880432f92630347da5484f50ef788ff960', '27079_PATCH_DATA_02.bin': '383b77757c3d4c88fb61a685583e48f936e4bcc697cde42136b0f7ca74feead8', '27079_PATCH_DATA_03.bin': '9c810d5913cc3eceaeadd125fa5fa05363ee413fb5140ed4ab846481eab82a66', '27079_PATCH_DATA_04.bin': 'd31aa96226d8aca191ef91e47ed1014534ca0f0bcccd2f8649d8a79aa05c43c5', '27079_PATCH_DATA_05.bin': 'f1be2934bf455a7639f852e357744856c904959df28765ebbe39baeff1d5a4a9', '27079_PATCH_DATA_06.bin': '020303c77bdedb2f0a5ce4bde55f7498d556e6ba1c30b03bdb7dcbf1c3c26c5e'}
BLOCKS={'c21f915c0f0fd9ec4d6e4997e5bb7f7427d48f58709931298e0b5b432bde23db': (0, 257945), '64f68754f2b95b7580ee40ebb35435979de72d7bd369a4d7fae4073663e3563a': (257945, 470794), '590d4f8ffd65c93e65d580eba72ff54951dd1ed368b6388190e60dd4f6b2001d': (470794, 16381345), '0d7d0e95122fb0f49ac797dbf6584cac87f2482e2144dd1d3d3f290a7e396a62': (16381345, 19351736)}
PATCHES={'27079_FORWARD_FULLINDEX.patch': ((19351736, 19845684), '4269baecc6bf4d570a8d1de17cd71938102e9268e4061efb02bd4ea10a94dfa4'), '27079_ROLLBACK_FULLINDEX.patch': ((19845684, 20339601), 'fe1d38f81e4c1d9a03756001ec8bf506b0c2fcb4f503905d8762c270b1a0460c')}

def unpack(folder):
    root=pathlib.Path(__file__).resolve().parent
    data=bytearray()
    for name,expected in CHUNKS.items():
        chunk=(root/name).read_bytes()
        if hashlib.sha256(chunk).hexdigest()!=expected:
            raise ValueError("Corrupt upload "+name)
        data.extend(chunk)
    def read(bounds):
        return gzip.decompress(data[bounds[0]:bounds[1]])
    result=[]
    for name,(bounds,expected) in PATCHES.items():
        raw=read(bounds)
        for key,loc in BLOCKS.items():
            raw=raw.replace(("@27079-"+key+"@").encode(),read(loc))
        if hashlib.sha256(raw).hexdigest()!=expected:
            raise ValueError("Reconstructed patch SHA mismatch "+name)
        path=pathlib.Path(folder)/name
        path.write_bytes(raw)
        result.append(path)
    return result
