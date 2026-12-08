#!/usr/bin/env bash
# Demo alur penuh SubsTrack API untuk presentasi (B.1.9).
#
#   ./scripts/demo.sh                          # server di http://localhost:8080
#   ./scripts/demo.sh http://192.168.1.5:8080  # lewat IP Mac (uji akses jaringan)
#   ./scripts/demo.sh --pause                  # berhenti di setiap langkah (tekan Enter)
#
# Alur: health → register → login → kategori → POST langganan → GET → PUT → PUT dengan
# version lama (409) → DELETE → GET (404). Setiap jalan memakai email baru, dan akun demo
# dihapus di akhir lewat mysql (langganannya ikut terhapus karena ON DELETE CASCADE),
# termasuk bila skrip berhenti di tengah. Kredensial database dibaca dari variabel
# environment atau .env, dan tidak pernah dicetak.
#
# Butuh: curl, jq (bawaan macOS), mysql (Homebrew), server sudah berjalan.

set -uo pipefail

BASE_URL="http://localhost:8080"
PAUSE=false
for arg in "$@"; do
    case "$arg" in
        --pause) PAUSE=true ;;
        -h|--help) sed -n '2,14p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
        http://*|https://*) BASE_URL="${arg%/}" ;;
        *) echo "Argumen tidak dikenal: $arg (lihat --help)" >&2; exit 2 ;;
    esac
done
API="$BASE_URL/api/v1"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"

for alat in curl jq; do
    command -v "$alat" >/dev/null || { echo "Butuh '$alat' di PATH." >&2; exit 2; }
done

# ---------- tampilan ----------
if [[ -t 1 ]]; then
    TEBAL=$'\e[1m'; REDUP=$'\e[2m'; HIJAU=$'\e[32m'; MERAH=$'\e[31m'; KUNING=$'\e[33m'; BIRU=$'\e[36m'; POLOS=$'\e[0m'; JQ_WARNA=-C
else
    TEBAL=""; REDUP=""; HIJAU=""; MERAH=""; KUNING=""; BIRU=""; POLOS=""; JQ_WARNA=-M
fi

NOMOR=0
LULUS=0
GAGAL=0
TMP="$(mktemp -d)"
BODY="$TMP/body.json"

judul() {
    NOMOR=$((NOMOR + 1))
    printf '\n%s%2d. %s%s\n' "$TEBAL" "$NOMOR" "$1" "$POLOS"
}

jeda() {
    if $PAUSE; then
        read -r -p "${REDUP}    [Enter] lanjut${POLOS}" _ </dev/tty
    fi
}

# panggil METODE PATH KODE_DIHARAPKAN [BODY_JSON] [TOKEN]
# Menulis body jawaban ke $BODY dan kode HTTP ke $KODE.
panggil() {
    local metode="$1" path="$2" harap="$3" data="${4:-}" token="${5:-}"
    local args=(-s -o "$BODY" -w '%{http_code}' -X "$metode" "$BASE_URL$path")
    [[ -n "$data" ]] && args+=(-H 'Content-Type: application/json' --data-binary "$data")
    [[ -n "$token" ]] && args+=(-H "Authorization: Bearer $token")

    printf '    %s%s %s%s' "$BIRU" "$metode" "$path" "$POLOS"
    [[ -n "$token" ]] && printf '%s  (Bearer %s…)%s' "$REDUP" "${token:0:12}" "$POLOS"
    printf '\n'
    if [[ -n "$data" ]]; then
        jq -c . <<<"$data" | sed "s/^/    ${REDUP}body: /; s/\$/${POLOS}/"
    fi

    : >"$BODY"
    KODE="$(curl "${args[@]}")" || KODE="000"
    if [[ "$KODE" == "$harap" ]]; then
        LULUS=$((LULUS + 1))
        printf '    %s✓ %s%s (diharapkan %s)\n' "$HIJAU" "$KODE" "$POLOS" "$harap"
    else
        GAGAL=$((GAGAL + 1))
        printf '    %s✗ %s%s (diharapkan %s)\n' "$MERAH" "$KODE" "$POLOS" "$harap"
    fi
}

# tampil FILTER_JQ: cetak ringkasan body jawaban, atau ProblemDetail bila error.
tampil() {
    [[ -s "$BODY" ]] || return 0
    if [[ "$KODE" =~ ^[45] ]]; then
        jq "$JQ_WARNA" '{status, code, detail, errors} | with_entries(select(.value != null))' "$BODY" 2>/dev/null | sed 's/^/    /' || cat "$BODY"
    else
        jq "$JQ_WARNA" "$1" "$BODY" 2>/dev/null | sed 's/^/    /' || cat "$BODY"
    fi
}

# ---------- pembersihan akun demo ----------
# Nilai dari variabel environment menang atas .env, sama seperti aplikasinya.
baca_env() {
    local nama="$1"
    if [[ -n "${!nama:-}" ]]; then
        printf '%s' "${!nama}"
    elif [[ -f "$ROOT/.env" ]]; then
        grep -E "^${nama}=" "$ROOT/.env" | tail -n 1 | cut -d= -f2-
    fi
}

EMAIL="demo-$(date +%Y%m%d%H%M%S)-$$@substrack.test"
PASSWORD="demo-rahasia-123"
AKUN_DIBUAT=false

bersihkan() {
    local status_keluar=$?
    if $AKUN_DIBUAT; then
        printf '\n%sPembersihan%s\n' "$TEBAL" "$POLOS"
        local url user pw host port db hasil
        url="$(baca_env SUBSTRACK_DB_URL)"
        user="$(baca_env SUBSTRACK_DB_USERNAME)"
        pw="$(baca_env SUBSTRACK_DB_PASSWORD)"
        # jdbc:mysql://host:port/db → host, port, db
        if [[ "$url" =~ ^jdbc:mysql://([^:/]+)(:([0-9]+))?/([A-Za-z0-9_]+) ]]; then
            host="${BASH_REMATCH[1]}"; port="${BASH_REMATCH[3]:-3306}"; db="${BASH_REMATCH[4]}"
        fi
        if ! command -v mysql >/dev/null; then
            printf '    %s! mysql tidak ditemukan; hapus manual akun %s%s\n' "$KUNING" "$EMAIL" "$POLOS"
        elif [[ -z "${db:-}" || -z "$user" || -z "$pw" ]]; then
            printf '    %s! SUBSTRACK_DB_URL/USERNAME/PASSWORD tidak lengkap di .env; hapus manual akun %s%s\n' \
                "$KUNING" "$EMAIL" "$POLOS"
        else
            # Email dibuat skrip ini sendiri (hanya huruf, angka, '-', '@', '.'), jadi aman
            # disisipkan ke SQL. Password lewat MYSQL_PWD supaya tidak muncul di daftar proses.
            hasil="$(MYSQL_PWD="$pw" mysql -h "$host" -P "$port" -u "$user" -N -B "$db" \
                -e "DELETE FROM users WHERE email = '$EMAIL'; SELECT ROW_COUNT();" 2>&1)"
            if [[ "$hasil" == "1" ]]; then
                printf '    %s✓%s akun %s dihapus dari database %s (langganan ikut terhapus)\n' \
                    "$HIJAU" "$POLOS" "$EMAIL" "$db"
            else
                printf '    %s! akun %s tidak terhapus: %s%s\n' "$KUNING" "$EMAIL" "$hasil" "$POLOS"
            fi
        fi
    fi
    rm -rf "$TMP"
    exit "$status_keluar"
}
trap bersihkan EXIT
trap 'exit 130' INT TERM

# ---------- alur demo ----------
printf '%sDemo SubsTrack API%s  %s%s%s\n' "$TEBAL" "$POLOS" "$BIRU" "$BASE_URL" "$POLOS"
printf '%sAkun demo: %s%s\n' "$REDUP" "$EMAIL" "$POLOS"

judul "Server dan database menyala"
panggil GET /actuator/health 200
tampil '.'
if [[ "$KODE" != "200" ]]; then
    printf '\n%sServer tidak bisa dihubungi di %s. Jalankan ./mvnw spring-boot:run dulu.%s\n' \
        "$MERAH" "$BASE_URL" "$POLOS"
    exit 1
fi
jeda

judul "Daftar akun baru (US-01)"
AKUN="$(jq -nc --arg e "$EMAIL" --arg p "$PASSWORD" '{email: $e, password: $p}')"
AKUN_DIBUAT=true
panggil POST /api/v1/auth/register 201 "$AKUN"
tampil '{id, email, role}'
jeda

judul "Masuk dan menerima token JWT"
panggil POST /api/v1/auth/login 200 "$AKUN"
TOKEN="$(jq -r '.accessToken // empty' "$BODY" 2>/dev/null)"
tampil '{tokenType, expiresIn, accessToken: (.accessToken[0:12] + "…"), user: .user.email}'
if [[ -z "$TOKEN" ]]; then
    printf '\n%sTidak ada token; demo dihentikan.%s\n' "$MERAH" "$POLOS"
    exit 1
fi
jeda

judul "Daftar kategori (publik, tanpa token)"
panggil GET /api/v1/categories 200
tampil '[.[] | "\(.id) \(.name)"] | join(", ")'
jeda

judul "Tambah langganan Netflix"
LANGGANAN='{
  "name": "Netflix", "priceIdr": 54990, "billingPeriod": "MONTHLY", "billingDay": 12,
  "nextPaymentDate": "2026-12-12", "status": "ACTIVE", "statusChangedAt": "2026-12-08",
  "categoryId": 1, "catalogServiceId": 1, "reminderDaysBefore": 3 }'
panggil POST /api/v1/subscriptions 201 "$LANGGANAN" "$TOKEN"
ID="$(jq -r '.id // empty' "$BODY" 2>/dev/null)"
tampil '{id, name, priceIdr, billingPeriod, nextPaymentDate, status, version}'
if [[ -z "$ID" ]]; then
    printf '\n%sLangganan tidak terbuat; demo dihentikan.%s\n' "$MERAH" "$POLOS"
    exit 1
fi
jeda

judul "Baca langganan itu kembali"
panggil GET "/api/v1/subscriptions/$ID" 200 "" "$TOKEN"
tampil '{id, name, priceIdr, nextPaymentDate, version}'
jeda

judul "Ubah harga dengan version 0 (version naik menjadi 1)"
UBAH="$(jq -c '. + {priceIdr: 65990, version: 0}' <<<"$LANGGANAN")"
panggil PUT "/api/v1/subscriptions/$ID" 200 "$UBAH" "$TOKEN"
tampil '{id, name, priceIdr, version, updatedAt}'
jeda

judul "Ubah lagi dengan version lama 0 (bentrok, misalnya dari HP lain)"
BASI="$(jq -c '. + {priceIdr: 49990, version: 0}' <<<"$LANGGANAN")"
panggil PUT "/api/v1/subscriptions/$ID" 409 "$BASI" "$TOKEN"
tampil '.'
jeda

judul "Hapus langganan (permanen)"
panggil DELETE "/api/v1/subscriptions/$ID" 204 "" "$TOKEN"
printf '    %s(204 tanpa body)%s\n' "$REDUP" "$POLOS"
jeda

judul "Baca lagi setelah dihapus"
panggil GET "/api/v1/subscriptions/$ID" 404 "" "$TOKEN"
tampil '.'

printf '\n%sHasil: %d/%d langkah sesuai harapan%s\n' \
    "$([[ $GAGAL -eq 0 ]] && echo "$HIJAU" || echo "$MERAH")" "$LULUS" "$((LULUS + GAGAL))" "$POLOS"
[[ $GAGAL -eq 0 ]]
