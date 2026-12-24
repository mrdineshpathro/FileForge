#!/usr/bin/env python3
"""Generate the FileForge update-manifest signing keypair (ECDSA P-256).

The PRIVATE key must be stored as a GitHub Actions secret
(UPDATE_SIGNING_PRIVATE_KEY) and never committed to the repository.
The PUBLIC key is embedded in the app (UpdateVerifier.kt).
"""
import base64
import pathlib
import sys

try:
    from cryptography.hazmat.primitives import serialization
    from cryptography.hazmat.primitives.asymmetric import ec
except ImportError:
    print("ERROR: the 'cryptography' package is required: pip install cryptography")
    sys.exit(1)

BANNER = """
============================================================
  FileForge Update Key Generator  ·  v1.0.0
  Developer : Dinesh Pathro  (github.com/mrdineshpathro)
  Support   : buymeacoffee.com/mrdineshpathro
============================================================
"""

def main() -> int:
    print(BANNER)
    out_dir = pathlib.Path(__file__).resolve().parent.parent / "release-keys"
    out_dir.mkdir(exist_ok=True)
    private_path = out_dir / "update-signing-private.pem"
    public_path = out_dir / "update-signing-public.pem"

    if private_path.exists():
        print(f"Refusing to overwrite existing key: {private_path}")
        return 1

    key = ec.generate_private_key(ec.SECP256R1())
    private_pem = key.private_bytes(
        serialization.Encoding.PEM,
        serialization.PrivateFormat.PKCS8,
        serialization.NoEncryption(),
    )
    public_der = key.public_key().public_bytes(
        serialization.Encoding.DER,
        serialization.PublicFormat.SubjectPublicKeyInfo,
    )
    private_path.write_bytes(private_pem)
    private_path.chmod(0o600)
    public_path.write_bytes(key.public_key().public_bytes(
        serialization.Encoding.PEM,
        serialization.PublicFormat.SubjectPublicKeyInfo,
    ))

    print(f"Private key (KEEP SECRET, set as UPDATE_SIGNING_PRIVATE_KEY):")
    print(f"  {private_path}")
    print(f"Public key (base64 DER - embed in UpdateVerifier.kt):")
    print(f"  {base64.b64encode(public_der).decode()}")
    print()
    print("Next steps:")
    print("  1. gh secret set UPDATE_SIGNING_PRIVATE_KEY < release-keys/update-signing-private.pem")
    print("  2. Replace TRUSTED_PUBLIC_KEY_BASE64 in UpdateVerifier.kt with the value above.")
    print("  3. Delete release-keys/ from disk when done (it is git-ignored).")
    return 0

if __name__ == "__main__":
    sys.exit(main())
