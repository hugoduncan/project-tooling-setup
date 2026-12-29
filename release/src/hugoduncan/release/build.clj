(ns hugoduncan.release.build
  "Clojure CLI tool entry points. Run from the consuming repository root."
  (:require [clojure.string :as str]
            [clojure.tools.build.api :as b]
            [hugoduncan.release :as release]
            [hugoduncan.release.project :as project]))

(defn prepare [_]
  (release/prepare "."))

(defn notes [{:keys [notes-file github-output preview dispatch]}]
  (when dispatch
    (let [{:keys [branch repository]} (project/settings ".")]
      (when-not (and (= (str "refs/heads/" branch) (System/getenv "GITHUB_REF"))
                     (= repository (System/getenv "GITHUB_REPOSITORY")))
        (throw (ex-info "Dispatch does not match release.edn" {:repository repository :branch branch})))))
  (release/write-notes "." notes-file github-output (true? preview)))

(defn clean [_]
  (b/delete {:path "target"}))

(defn- pom-data [{:keys [description repository license]}]
  (let [url (str "https://github.com/" repository)]
    [[:description description]
     [:url url]
     [:licenses [:license [:name (:name license)] [:url (:url license)] [:distribution "repo"]]]
     [:scm [:url url]
      [:connection (str "scm:git:" url ".git")]
      [:developerConnection (str "scm:git:ssh://git@github.com/" repository ".git")]]]))

(defn jar [_]
  (let [{:keys [lib] :as config} (project/settings ".")
        version (project/version "." config false)
        class-dir "target/classes"
        jar-file (str "target/" (name lib) "-" version ".jar")
        basis (b/create-basis {:project "deps.edn" :user nil :aliases []})]
    (clean nil)
    (b/write-pom {:class-dir class-dir :lib lib :version version :basis basis
                  :src-pom :none :src-dirs ["src"] :pom-data (pom-data config)})
    (b/copy-dir {:src-dirs ["src"] :target-dir class-dir})
    (b/copy-file {:src "LICENSE" :target (str class-dir "/LICENSE")})
    (b/jar {:class-dir class-dir :jar-file jar-file})
    {:jar-file jar-file
     :pom-file (str class-dir "/META-INF/maven/" lib "/pom.xml")
     :version version}))

(defn deploy [{:keys [github-output] :as options}]
  (doseq [key ["CLOJARS_USERNAME" "CLOJARS_PASSWORD"]]
    (when (str/blank? (System/getenv key))
      (throw (ex-info (str "Missing deployment credential: " key) {}))))
  (let [deploy! (requiring-resolve 'deps-deploy.deps-deploy/deploy)
        {:keys [jar-file pom-file] :as artifact} (jar options)]
    (deploy! {:installer :remote :artifact jar-file :pom-file pom-file})
    (when github-output (project/append-outputs github-output artifact))
    artifact))
