#!/usr/bin/env bash
# Prepares a new Ubuntu 24.04 server for the site: swap, Docker, and what it does at night (docs/deploy/first-setup.md, step 8).
# Copy it to the server and run it there with: sudo bash setup-server.sh
# Running it again changes nothing that is already right.
set -euo pipefail

timezone=Asia/Bangkok # the updates below come at night in this place
user=${SUDO_USER:?Run this with sudo, as the user who logs in}
export DEBIAN_FRONTEND=noninteractive
wait_for_apt=(-o DPkg::Lock::Timeout=300) # a new server may be updating itself right now

echo '1/5 Swap: 2 GB on the disk, for moments when the 1 GB of memory is not enough'
if [ ! -f /swapfile ]; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile > /dev/null
  swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi
echo 'vm.swappiness = 10' > /etc/sysctl.d/60-max-flow-racer.conf # only when it is really needed
sysctl --quiet --load=/etc/sysctl.d/60-max-flow-racer.conf

echo '2/5 Updates of Ubuntu'
timedatectl set-timezone "$timezone"
apt-get update -qq
apt-get "${wait_for_apt[@]}" upgrade -y -qq > /dev/null

echo '3/5 Docker, from Ubuntu, so that its security updates come by themselves too'
apt-get "${wait_for_apt[@]}" install -y -qq docker.io docker-compose-v2 unattended-upgrades > /dev/null
usermod --append --groups docker "$user"

echo '4/5 Security updates: every night at 3, and a restart at 4 when one needs it'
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

echo '5/5 New versions of the site: every night at 4:30, when the updates above are done'
update=$(getent passwd "$user" | cut -d: -f6)/site/deploy/update-site.sh
cat > /etc/systemd/system/update-site.service << END
[Unit]
Description=Put the newest version of MaxFlow Racer online
ConditionPathExists=$update
Wants=network-online.target
After=network-online.target docker.service

[Service]
Type=oneshot
User=$user
ExecStart=$update --at-night
TimeoutStartSec=30min
END
cat > /etc/systemd/system/update-site.timer << 'END'
[Unit]
Description=Update MaxFlow Racer at night

[Timer]
OnCalendar=*-*-* 04:30

[Install]
WantedBy=timers.target
END

systemctl daemon-reload
systemctl restart apt-daily-upgrade.timer
systemctl enable --quiet --now update-site.timer

echo
docker --version
docker compose version
free -m
if [ -f /var/run/reboot-required ]; then echo 'Restart the server once: sudo reboot'; else echo 'Done, no restart needed.'; fi
