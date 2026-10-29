// Executed by the official MongoDB image during first initialization only.
const databaseName = process.env.MONGO_APP_DATABASE;
const username = process.env.MONGO_APP_USERNAME;
const password = process.env.MONGO_APP_PASSWORD;
if (!databaseName || !username || !password) {
    throw new Error("MONGO_APP_DATABASE, MONGO_APP_USERNAME and MONGO_APP_PASSWORD are required");
}
db.getSiblingDB(databaseName).createUser({
    user: username,
    pwd: password,
    roles: [{role: "readWrite", db: databaseName}]
});
