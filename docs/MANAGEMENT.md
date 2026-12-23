# Operating LoopIn locally

Use [Explore Demo](http://127.0.0.1:5173) for demonstrations. Choose User, Vendor or Admin in separate browser profiles. Check the isolated demo banner and port 5174. Changes are shared with other demo visitors and persist across launches. Avoid sensitive information. Use the primary site with fresh test accounts for recovery, files and account administration.

## Accounts and organizations

1. Register on 5173. A trusted database operator can bootstrap the first administrator using the ADMIN statement in [API notes](api.md) after checking the account email. Sign in again. Avoid manual role updates thereafter.
2. Open Vendor and submit a business name, approximate locality and service radius. An administrator reviews the Vendors module and approves or rejects the application. Refresh the session after a permission change.
3. In Vendor, publish a product with rupee price, units and discount. Verify the resulting stock under Inventory. A different buyer uses Market to reserve one unit. Mark it ready as seller, collect as buyer and confirm return as seller for borrowed goods. Financial settlement is offline.
4. Open Admin and select a module using Manage. Search by a record field and use filters or page controls where available. Check identifiers before confirming a change. Look up the resulting action in the appropriate service audit view. Reports require review and a separate moderation decision. Resolving a report alone does not suspend anyone.
5. For a local verification or password reset, request a code in the UI. The simulated mailbox is inside auth-service. A trusted local operator can run `docker compose exec auth-service cat /tmp/loopin-mail-UUID-verify` or use the suffix `-reset`, substituting the account UUID. Codes expire after 15 minutes and work once. Never send mailbox contents to another account.

## Circles

Select the locality and open Circles. Use Start a community, choose the kind and enable restricted entry for private groups. A second user requests membership. The owner opens the roster and approves the pending member. Promote an active member to moderator to allow announcements and scoped moderation. Use the community feed for posts, hide inappropriate content and report abuse for administrator review. Admins can manage membership through Circles and archive or reopen a community under Admin. Removal prevents ordinary rejoining. Ownerless legacy circles may need administrator intervention.

## Grocery handover

Publish a future grocery trip with limited capacity. From a second account in range, request an item on the trip card. Check History as the owner and accept. Open private chat as both participants. After delivery the requester confirms receipt and may review the helper. Check the helper inbox and points. Provide handover instructions only to the participant.