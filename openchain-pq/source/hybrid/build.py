"""Prepare pinned Besu class replacements; package them in their original modules."""
import io
import subprocess
import tarfile
from pathlib import Path

root = Path(__file__).resolve().parent
repo = root.parent / "besu-hybrid-lab"
rev = "ee9c64c8ed031cba5c6bcdb502a79c03c3a467c4"
assert subprocess.check_output(["git","-C",str(repo),"rev-parse","HEAD"],text=True).strip()==rev
hybrid = "org.hyperledger.besu.consensus.common.bft.HybridSeal"
decoder = "SignatureAlgorithmFactory.getInstance()::decodeSignature"
patches = {
    "MessageFactory": ("nodeKey.sign(Bytes32.wrap(payload.hashForSignature().getBytes()))",
        "HybridSeal.sign(nodeKey.sign(Bytes32.wrap(payload.hashForSignature().getBytes())),payload.hashForSignature().getBytes(),payload.getMessageType(),payload.getRoundIdentifier().getSequenceNumber())"),
    "QbftRound": ("nodeKey.sign(Bytes32.wrap(commitHash.getBytes()))",
        "HybridSeal.sign(nodeKey.sign(Bytes32.wrap(commitHash.getBytes())),commitHash.getBytes(),255,getRoundIdentifier().getSequenceNumber())"),
    "SignedData": ("Util.signatureToAddress(signature, msgHash)", "HybridSeal.author(signature,msgHash,payload.getMessageType(),payload.getRoundIdentifier().getSequenceNumber())"),
    "CommitValidator": ("Util.signatureToAddress(payload.getCommitSeal(), expectedCommitDigest)", "HybridSeal.author(payload.getCommitSeal(),expectedCommitDigest,255,payload.getRoundIdentifier().getSequenceNumber())"),
    "BftBlockInterface": ("Util.signatureToAddress(p, committerHash)", "HybridSeal.author(p,committerHash,255,header.getNumber())"),
    "BftBlockHashing": ("Util.signatureToAddress(p, committerHash)", "HybridSeal.author(p,committerHash,255,header.getNumber())"),
    "BftMessage": (decoder, "HybridSeal::decode"),
    "CommitPayload": (decoder, "HybridSeal::decode"),
    "QbftExtraDataCodec": ("SignatureAlgorithmFactory.getInstance().decodeSignature(rlp.readBytes())", "HybridSeal.decode(rlp.readBytes())"),
}
files = {"common/HybridSeal.java": (root/"HybridSeal.java").read_bytes()}
for name,(old,new) in patches.items():
    paths=[p for p in (repo/"consensus").rglob(name+".java") if p.relative_to(repo/"consensus").parts[0] in ("common","qbft-core","qbft") and "/src/main/" in p.as_posix()]
    assert len(paths)==1,paths
    path=paths[0]
    source=subprocess.check_output(["git","-C",str(repo),"show",rev+":"+path.relative_to(repo).as_posix()]).decode()
    assert source.count(old)==1,name
    files[path.relative_to(repo/"consensus").parts[0]+"/"+path.name]=source.replace(old,new.replace("HybridSeal",hybrid)).encode()
dockerfile="""FROM cookchain-pq-lab:26.9.0 AS base
FROM eclipse-temurin:25-jdk AS compiler
COPY --from=base /opt/besu/lib /libbesu
COPY . /src
RUN set -eu; for m in common qbft-core qbft; do mkdir /tmp/classes; javac -proc:none -cp '/libbesu/*' -d /tmp/classes /src/$m/*.java; jar --update --file /libbesu/besu-consensus-$m-26.9.0.jar -C /tmp/classes .; rm -r /tmp/classes; done
FROM base
COPY --from=compiler /libbesu/besu-consensus-*.jar /opt/besu/lib/
"""
files["Dockerfile"]=dockerfile.encode()
archive=io.BytesIO()
with tarfile.open(fileobj=archive,mode="w:gz") as tar:
    for name,data in files.items():
        info=tarfile.TarInfo(name)
        info.size=len(data)
        tar.addfile(info,io.BytesIO(data))
subprocess.run(["docker","build","-t","cookchain-hybrid-qbft:height-v2","-"],input=archive.getvalue(),check=True)
