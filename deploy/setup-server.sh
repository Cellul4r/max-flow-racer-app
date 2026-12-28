#!/usr/bin/env bash
# Prepares a new Ubuntu 24.04 server for the site: swap, Docker, and updates at night (docs/deploy.md, step 8).
# Copy it to the server and run it there with: sudo bash setup-server.sh
# Running it again changes nothing that is already right.
set -euo pipefail

timezone=Asia/Bangkok # the updates below come at night in this place
user=${SUDO_USER:?Run this with sudo, as the user who logs in}
export DEBIAN_FRONTEND=noninteractive
wait_for_apt=(-o DPkg::Lock::Timeout=300) # a new server may be updating itself right now

echo '1/4 Swap: 2 GB on the disk, for moments when the 1 GB of memory is not enough'
if [ ! -f /swapfile ]; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile > /dev/null
  swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi
echo 'vm.swappiness = 10' > /etc/sysctl.d/60-max-flow-racer.conf # only when it is really needed
sysctl --quiet --load=/etc/sysctl.d/60-max-flow-racer.conf

echo '2/4 Updates of Ubuntu'
timedatectl set-timezone "$timezone"
apt-get update -qq
apt-get "${wait_for_apt[@]}" upgrade -y -qq > /dev/null

echo '3/4 Docker, from Ubuntu, so that its security updates come by themselves too'
apt-get "${wait_for_apt[@]}" install -y -qq docker.io docker-compose-v2 unattended-upgrades > /dev/null
usermod --append --groups docker "$user"

echo '4/4 Security updates: every night at 3, and a restart at 4 when one needs it'
cat > /etc/apt/apt.conf.d/60max-flow-racer << 'END'
APT::Periodic::Update-Package-Lists "1";
APT::Periodic::Unattended-Upgrade "1";
Unattended-Upgrade::Automatic-Reboot "true";
Unattended-Upgrade::Automatic-Reboot-Time "04:00";
END
mkdir -p /etc/systemd/system/apt-daily-upgrade.timer.d
cat > /etc/systemd/system/apt-daily-upgrade.timer.d/at-night.conf << 'END'
[Timer]
OnCalendar=
OnCalendar=*-*-* 03:00
RandomizedDelaySec=15m
END
systemctl daemon-reload
systemctl restart apt-daily-upgrade.timer

echo
docker --version
docker compose version
free -m
if [ -f /var/run/reboot-required ]; then echo 'Restart the server once: sudo reboot'; else echo 'Done, no restart needed.'; fi
