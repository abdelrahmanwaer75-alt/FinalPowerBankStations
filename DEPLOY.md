# Free server deployment

The deployment uses an Oracle Cloud Always Free Ubuntu VM as one small host for the React site, Spring Boot API, and MySQL. Caddy provides HTTPS. GitHub Actions rebuilds and restarts the app automatically after every push to `main`. The MySQL data and uploaded return photos live in Docker volumes on the VM.

This is a hobby/demo setup. Oracle may reclaim a VM it considers idle, and capacity for free VMs can be limited. Keep a database backup somewhere outside the VM.

## 1. Create the free server

1. Create an [Oracle Cloud Free Tier account](https://www.oracle.com/cloud/free/). Choose the home region carefully. Oracle currently requires a phone number and a payment card for most signups; Always Free resources are not billed, but check that the resources you create are marked **Always Free**.
2. In OCI, create an Ubuntu VM using the **VM.Standard.A1.Flex** Always Free shape, within the account's free limits. Save its public IPv4 address and the SSH private key securely.
3. Assign a reserved public IPv4 address so it does not change when the VM restarts.
4. In the VM's subnet security list/NSG and the Ubuntu firewall, allow inbound TCP 22 for SSH and TCP 80/443 from the internet. GitHub-hosted Actions runners have changing public IPs, so a standard Actions deploy needs SSH reachable publicly; keep SSH key authentication enabled, disable password/root SSH login, and never expose port 3306.
5. Register a domain or free DNS subdomain and point its A record to the VM's reserved IPv4 address. Wait for DNS to resolve before the first deploy; Caddy needs the domain to issue an HTTPS certificate.

## 2. Prepare Docker on the VM

SSH to the VM, upload `deploy/bootstrap-ubuntu.sh` (or clone this repository), then run:

```bash
sudo bash deploy/bootstrap-ubuntu.sh
```

Log out and back in. Edit `~/powerbank/.env` and set `DOMAIN` to the DNS name you pointed at the VM. Keep the generated passwords and JWT secret. The file already has restrictive permissions.

To enable email OTP later, set `MAIL_ENABLED=true`, then add `MAILJET_API_KEY`, `MAILJET_SECRET_KEY`, and the verified `MAIL_FROM` address in this server-only file. Never commit these values or send them in chat.

## 3. Allow GitHub Actions to SSH

Create a dedicated SSH key pair for deployment on your own computer. Add the **public** key to the VM user's `~/.ssh/authorized_keys`. In the GitHub repository, open **Settings → Secrets and variables → Actions → New repository secret** and add:

| Secret | Value |
| --- | --- |
| `DEPLOY_HOST` | VM's reserved public IPv4 address |
| `DEPLOY_USER` | Ubuntu login name, usually `ubuntu` |
| `DEPLOY_SSH_KEY` | Entire private deployment key, including its begin/end lines |
| `DEPLOY_KNOWN_HOSTS` | Verified SSH host key line for this VM |

Obtain the host key line with `ssh-keyscan -H <VM-IP>` and compare its fingerprint with the VM's actual SSH host key over a trusted SSH session before saving it. Do not disable host-key checking.

## 4. Deploy

Commit and push this setup to the repository's `main` branch. In GitHub, open **Actions → Deploy website** to watch the first run. Later pushes to `main` deploy automatically. The action rebuilds Docker images, but Docker volumes preserve MySQL data and uploaded photos. The schema file runs only when MySQL initializes a brand-new data volume; do not manually run `database/schema.sql` against an existing database because it drops and recreates the `powerbank_stations` database.

The existing local OTP console fallback stays disabled in this production configuration. Email delivery remains disabled until the Mailjet values are set in the server `.env` file.
