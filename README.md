# Generic Skyblock Web

website and backend api for [genericskyblockmod.com](https://genericskyblockmod.com)

* `web/` - next.js frontend
* `backend/` - ktor backend for update checks, profile viewer, lowestbin prices and discord webhooks

## setup

1. `cp .env.example .env` and fill in your values
2. run the backend

```sh
cd backend
./gradlew run
```

3. run the frontend

```sh
cd web
npm install
npm run dev
```

## repos

* [generic-skyblock-mod](https://github.com/Generic-Skyblock-Inc/generic-skyblock-mod) - minecraft fabric mod for 26.2 and 26.3
* [generic-skyblock-loader](https://github.com/Generic-Skyblock-Inc/generic-skyblock-loader) - preboot auto update loader jar
* [generic-skyblock-web](https://github.com/Generic-Skyblock-Inc/generic-skyblock-web) - website and api ([genericskyblockmod.com](https://genericskyblockmod.com))
* [generic-skyblock-bot](https://github.com/Generic-Skyblock-Inc/generic-skyblock-bot) - discord skyblock stats bot
