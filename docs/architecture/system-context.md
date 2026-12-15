# System context

```mermaid
flowchart LR
    Actors["Customer / Provider / Admin"]
    Web["Next.js UI + BFF"]
    API["API Gateway"]
    Services["Identity · Profile · Catalog · Booking · Review · Notification"]
    Store["MySQL\none server, separate schemas"]
    Events["RabbitMQ"]
    Ops["Backup Service"]
    Recovery["Isolated recovery MySQL"]

    Actors --> Web --> API --> Services
    Services --> Store
    Services --> Events
    Ops --> Store
    Ops --> Recovery
```

Admin là role/portal, không phải deployable. Backup Service là operational component; Payment và Marketplace không phải backend services. Browser đi qua BFF/Gateway; internal APIs không route qua Gateway. Service owner kiểm tra role/ownership và không đọc schema của service khác. Trạng thái hiện tại nằm trong [DEVELOPMENT_STATUS](../DEVELOPMENT_STATUS.md).
