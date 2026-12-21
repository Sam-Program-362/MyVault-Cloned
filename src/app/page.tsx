import AppShell from "@/components/AppShell";
import VaultLockGate from "@/components/VaultLockGate";

export default function HomePage() {
  return (
    <VaultLockGate>
      <AppShell />
    </VaultLockGate>
  );
}
