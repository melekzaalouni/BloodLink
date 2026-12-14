
#!/usr/bin/env bash

# ==========================================
# BLOODLINK - SCENARIOS DE TEST
# REST : API Gateway -> Donor Service
# gRPC : Stock Service
# SOAP : Hospital Service
# ==========================================

set -u

REST="http://localhost:8080/api/v1"
SOAP="http://localhost:8083/ws"
PASS=0
FAIL=0

# ---------- Fonctions communes ----------

check_status() {
    local name="$1"
    local expected="$2"
    local actual="$3"

    if [ "$actual" = "$expected" ]; then
        echo " [OK] $name (HTTP/gRPC $actual)"
        PASS=$((PASS + 1))
    else
        echo " [FAIL] $name (attendu: $expected, obtenu: $actual)"
        FAIL=$((FAIL + 1))
    fi
}

# ==========================================
# 1. TESTS REST
# ==========================================

echo ""
echo "=========================================="
echo "             TESTS REST"
echo "=========================================="

# Only run with a local sandbox database and outbound mail disabled.
EMAIL="bloodlink.test.$(date +%s)@example.test"
PASSWORD="LocalSyntheticFixture123"
CIN=$((10000000 + RANDOM * 100 + RANDOM % 100))

login_donor() {
    local email="$1" cin="$2"
    curl -fsS -H "Content-Type: application/json" \
        -d "$(jq -nc --arg email "$email" --arg cin "$cin" --arg pass "$PASSWORD" '{role:"DONOR",email:$email,cin:$cin,password:$pass}')" \
        "$REST/access/login" | jq -er .token
}

DONOR_JSON=$(cat <<EOF
{
  "fullName": "BloodLink Test",
  "email": "$EMAIL",
  "phone": "+21612345678",
  "bloodType": "O+",
  "lastDonation": "2026-01-15",
  "city": "Monastir",
  "cin": "$CIN",
  "password": "$PASSWORD"
}
EOF
)

# 1.1 Création donneur : 201
HTTP=$(curl -sS -o /tmp/bloodlink-donor.json -w "%{http_code}" \
    -H "Content-Type: application/json" \
    -d "$DONOR_JSON" \
    "$REST/donors")

check_status "Création donneur" 201 "$HTTP"

DONOR_ID=$(grep -o '"id":[0-9]*' /tmp/bloodlink-donor.json | cut -d: -f2)

if [ -z "$DONOR_ID" ]; then
    echo "[STOP] Impossible de récupérer DONOR_ID."
    exit 1
fi

echo "    Donor ID: $DONOR_ID"
TOKEN=$(login_donor "$EMAIL" "$CIN") || exit 1

# 1.2 Email dupliqué : 409
HTTP=$(curl -sS -o /tmp/bloodlink-duplicate.json -w "%{http_code}" \
    -H "Content-Type: application/json" \
    -d "$DONOR_JSON" \
    "$REST/donors")

check_status "Email dupliqué" 409 "$HTTP"

# 1.3 Données invalides : 400
INVALID_JSON='{
  "fullName": "Invalid Test",
  "email": "invalid-email",
  "phone": "+21612345678",
  "bloodType": "ZZ",
  "lastDonation": "2026-01-15"
}'

HTTP=$(curl -sS -o /tmp/bloodlink-invalid.json -w "%{http_code}" \
    -H "Content-Type: application/json" \
    -d "$INVALID_JSON" \
    "$REST/donors")

check_status "Données invalides" 400 "$HTTP"

# 1.4 Lecture donneur : 200
HTTP=$(curl -sS -o /tmp/bloodlink-read.json -w "%{http_code}" \
    -H "Authorization: Bearer $TOKEN" "$REST/donors/$DONOR_ID")

check_status "Lecture donneur" 200 "$HTTP"

# 1.5 Liste privée : 401 sans authentification
HTTP=$(curl -sS -o /tmp/bloodlink-list.json -w "%{http_code}" \
    "$REST/donors")

check_status "Liste donneurs privée" 401 "$HTTP"

# 1.6 Un autre identifiant n’est pas accessible (403)
HTTP=$(curl -sS -o /tmp/bloodlink-not-found.json -w "%{http_code}" \
    -H "Authorization: Bearer $TOKEN" "$REST/donors/99999999")

check_status "Accès au dossier d’un autre donneur refusé" 403 "$HTTP"

# 1.7 Rendez-vous valide : 201
APPOINTMENT_DATE=$(date -d "+3 days" +%Y-%m-%d)
APPOINTMENT_JSON=$(cat <<EOF
{
  "bankName": "Blood Bank Monastir",
  "scheduledAt": "${APPOINTMENT_DATE}T10:00:00"
}
EOF
)

HTTP=$(curl -sS -o /tmp/bloodlink-appointment.json -w "%{http_code}" \
    -H "Content-Type: application/json" \
    -H "Authorization: Bearer $TOKEN" -d "$APPOINTMENT_JSON" \
    "$REST/donors/$DONOR_ID/appointments")

check_status "Rendez-vous valide" 201 "$HTTP"

# 1.8 Créer un second donneur pour tester R3
EMAIL_R3="bloodlink.r3.$(date +%s)@example.test"
CIN_R3=$((CIN + 1))
R3_LAST_DONATION=$(date +%Y-%m-%d)
R3_TOO_SOON_DATE=$(date -d "+30 days" +%Y-%m-%d)

R3_JSON=$(cat <<EOF
{
  "fullName": "BloodLink R3 Test",
  "email": "$EMAIL_R3",
  "phone": "+21698765432",
  "bloodType": "A+",
  "lastDonation": "$R3_LAST_DONATION",
  "city": "Monastir",
  "cin": "$CIN_R3",
  "password": "$PASSWORD"
}
EOF
)

HTTP=$(curl -sS -o /tmp/bloodlink-r3-donor.json -w "%{http_code}" \
    -H "Content-Type: application/json" \
    -d "$R3_JSON" \
    "$REST/donors")

check_status "Création donneur test R3" 201 "$HTTP"

R3_ID=$(grep -o '"id":[0-9]*' /tmp/bloodlink-r3-donor.json | cut -d: -f2)

if [ -n "$R3_ID" ]; then
    TOKEN_R3=$(login_donor "$EMAIL_R3" "$CIN_R3") || exit 1
    # Rendez-vous 30 jours après le dernier don : R3 doit refuser
    TOO_SOON=$(cat <<EOF
{
  "bankName": "Blood Bank Monastir",
  "scheduledAt": "${R3_TOO_SOON_DATE}T10:00:00"
}
EOF
)

    HTTP=$(curl -sS -o /tmp/bloodlink-r3.json -w "%{http_code}" \
        -H "Content-Type: application/json" \
        -H "Authorization: Bearer $TOKEN_R3" -d "$TOO_SOON" \
        "$REST/donors/$R3_ID/appointments")

    check_status "R3 - délai inférieur à 56 jours" 422 "$HTTP"
else
    echo "[FAIL] R3 : impossible de récupérer le second donneur"
    FAIL=$((FAIL + 1))
fi

# ==========================================
# 2. TESTS gRPC
# ==========================================

echo ""
echo "=========================================="
echo "             TESTS gRPC"
echo "=========================================="

# 2.1 GetStock O-
if grpcurl -plaintext -d '{"blood_type":"O-"}' \
    localhost:9090 bloodlink.stock.v1.StockService/GetStock \
    > /tmp/bloodlink-stock.json 2>/tmp/bloodlink-grpc-error.txt; then
    echo " [OK] GetStock O-"
    PASS=$((PASS + 1))
else
    echo " [FAIL] GetStock O-"
    FAIL=$((FAIL + 1))
fi

# 2.2 Type invalide
if grpcurl -plaintext -d '{"blood_type":"ZZ"}' \
    localhost:9090 bloodlink.stock.v1.StockService/GetStock \
    > /tmp/bloodlink-invalid-stock.json 2>/tmp/bloodlink-grpc-error.txt; then
    echo " [FAIL] Type invalide : accepté"
    FAIL=$((FAIL + 1))
else
    if grep -q "InvalidArgument" /tmp/bloodlink-grpc-error.txt; then
        echo " [OK] Type invalide : InvalidArgument"
        PASS=$((PASS + 1))
    else
        echo " [FAIL] Type invalide : erreur inattendue"
        FAIL=$((FAIL + 1))
    fi
fi

# 2.3 Streaming : 8 groupes
if grpcurl -plaintext \
    -d '{"interval_seconds":1,"max_updates":1}' \
    localhost:9090 bloodlink.stock.v1.StockService/StreamStockLevels \
    > /tmp/bloodlink-stream.json 2>/tmp/bloodlink-grpc-error.txt; then

    COUNT=$(grep -c '"blood_type"' /tmp/bloodlink-stream.json)
    check_status "Streaming des 8 groupes" 8 "$COUNT"
else
    echo " [FAIL] Streaming des stocks"
    FAIL=$((FAIL + 1))
fi

# 2.4 UpdateStock : ajouter 1 puis retirer 1 pour restaurer
if grpcurl -plaintext -d '{"blood_type":"A+","delta":1}' \
    localhost:9090 bloodlink.stock.v1.StockService/UpdateStock \
    > /tmp/bloodlink-update.json 2>/tmp/bloodlink-grpc-error.txt; then

    if grpcurl -plaintext -d '{"blood_type":"A+","delta":-1}' \
        localhost:9090 bloodlink.stock.v1.StockService/UpdateStock \
        > /tmp/bloodlink-restore.json 2>/tmp/bloodlink-grpc-error.txt; then
        echo " [OK] UpdateStock A+ (stock restauré)"
        PASS=$((PASS + 1))
    else
        echo " [FAIL] Restauration du stock A+"
        FAIL=$((FAIL + 1))
    fi
else
    echo " [FAIL] UpdateStock A+"
    FAIL=$((FAIL + 1))
fi

# 2.5 Retrait supérieur au stock : FailedPrecondition
if grpcurl -plaintext -d '{"blood_type":"O-","delta":-100}' \
    localhost:9090 bloodlink.stock.v1.StockService/UpdateStock \
    > /tmp/bloodlink-insufficient.json 2>/tmp/bloodlink-grpc-error.txt; then
    echo " [FAIL] Retrait excessif accepté"
    FAIL=$((FAIL + 1))
else
    if grep -q "FailedPrecondition" /tmp/bloodlink-grpc-error.txt; then
        echo " [OK] Retrait excessif : FailedPrecondition"
        PASS=$((PASS + 1))
    else
        echo " [FAIL] Retrait excessif : erreur inattendue"
        FAIL=$((FAIL + 1))
    fi
fi

# ==========================================
# 3. TESTS SOAP
# ==========================================

echo ""
echo "=========================================="
echo "             TESTS SOAP"
echo "=========================================="

# 3.1 Demande valide : 200
HTTP=$(curl -sS -o /tmp/bloodlink-soap-valid.xml -w "%{http_code}" \
    -H "Content-Type: text/xml" \
    --data-binary @postman/soap/request-valid.xml \
    "$SOAP")

check_status "RequestBloodUnits valide" 200 "$HTTP"

# 3.2 99 unités : SOAP Fault 500
HTTP=$(curl -sS -o /tmp/bloodlink-soap-invalid.xml -w "%{http_code}" \
    -H "Content-Type: text/xml" \
    --data-binary @postman/soap/request-invalid-units.xml \
    "$SOAP")

check_status "RequestBloodUnits invalide" 500 "$HTTP"

# 3.3 ID inconnu : SOAP Fault 500
HTTP=$(curl -sS -o /tmp/bloodlink-soap-unknown.xml -w "%{http_code}" \
    -H "Content-Type: text/xml" \
    --data-binary @postman/soap/request-unknown-id.xml \
    "$SOAP")

check_status "CheckRequestStatus ID inconnu" 500 "$HTTP"

# ==========================================
# RÉSUMÉ
# ==========================================

echo ""
echo "=========================================="
echo "             RÉSUMÉ FINAL"
echo "=========================================="
echo "Tests réussis : $PASS"
echo "Tests échoués : $FAIL"
echo "=========================================="

if [ "$FAIL" -gt 0 ]; then
    exit 1
fi

exit 0
