#!/usr/bin/env bash
# One-time setup on a fresh Ubuntu server (Oracle Cloud Always Free, Google Cloud e2-micro, any VPS).
# Usage (on the server, in the folder where attendants-deploy.tar.gz was uploaded):
#     bash server-setup.sh
# Safe to run again: it skips what is already done.
set -euo pipefail

APP_DIR="$HOME/attendants"
ARCHIVE="${1:-$HOME/attendants-deploy.tar.gz}"

echo "== 1/5 Installing Docker =="
if ! command -v docker >/dev/null 2>&1; then
    sudo apt-get update -y
    sudo apt-get install -y docker.io docker-compose-v2 iptables-persistent
    sudo systemctl enable --now docker
else
    echo "Docker already installed."
fi

echo "== 2/5 Opening ports 80 and 443 in the server firewall =="
# Oracle's Ubuntu images block everything except SSH with iptables (harmless elsewhere). Also open them in the
# cloud console firewall (Oracle: Security List; Google Cloud: "Allow HTTP/HTTPS traffic") — see the guide.
for rule in "tcp 80" "tcp 443" "udp 443"; do
    set -- $rule
    if ! sudo iptables -C INPUT -p "$1" --dport "$2" -j ACCEPT 2>/dev/null; then
        sudo iptables -I INPUT 1 -p "$1" --dport "$2" -j ACCEPT
    fi
done
sudo netfilter-persistent save >/dev/null 2>&1 || sudo sh -c 'iptables-save > /etc/iptables/rules.v4'

echo "== 3/5 Swap (only on small servers) =="
MEM_MB=$(free -m | awk '/^Mem:/{print $2}')
if [ "$MEM_MB" -lt 3000 ] && [ ! -f /swapfile ]; then
    sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile
    sudo mkswap /swapfile && sudo swapon /swapfile
    echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
    echo "Added 2 GB swap (server has ${MEM_MB} MB RAM)."
else
    echo "Not needed (${MEM_MB} MB RAM)."
fi

echo "== 4/5 Unpacking the app =="
if [ ! -f "$ARCHIVE" ]; then
    echo "ERROR: $ARCHIVE not found. Upload build/attendants-deploy.tar.gz first (see the guide)." >&2
    exit 1
fi
mkdir -p "$APP_DIR"
# Keep company data and settings when updating: only program files are replaced.
rm -rf "$APP_DIR/server"
tar -xzf "$ARCHIVE" -C "$APP_DIR"
mkdir -p "$APP_DIR/data"

echo "== 5/5 Settings file =="
if [ ! -f "$APP_DIR/.env" ]; then
    cp "$APP_DIR/.env.example" "$APP_DIR/.env"
    echo
    echo ">>> Now edit the settings:   nano $APP_DIR/.env"
    echo ">>> Fill in DOMAIN, ACME_EMAIL, COMPANY_NAME, ADMIN_PIN. Then start:"
else
    echo "Existing .env kept. Start/update with:"
fi
echo "    cd $APP_DIR && sudo docker compose up -d --build"
echo "    sudo docker compose logs server | grep -iE 'face|attendants'"
