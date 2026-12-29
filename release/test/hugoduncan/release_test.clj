(ns hugoduncan.release-test
  (:require [clojure.edn :as edn]
            [clojure.java.io :as io]
            [clojure.java.shell :as shell]
            [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [hugoduncan.release.notes :as notes]
            [hugoduncan.release.notes-test]
            [hugoduncan.release.readme-test :as readme-test]
            [hugoduncan.release :as release])
  (:import [java.nio.file Files]
           [java.time LocalDate ZoneOffset]))

(def initial "## [Unreleased]\n\nNew feature\n\n## [0.1.9] - 2025-01-01\nPrior notes\n")

(defn- git [dir & args]
  (let [{:keys [exit out err]} (apply shell/sh "git" (concat args [:dir dir]))]
    (when-not (zero? exit) (throw (ex-info err {:args args :exit exit})))
    (str/trim out)))

(defn- with-project [f]
  (let [root (.toFile (Files/createTempDirectory "release-test-" (make-array java.nio.file.attribute.FileAttribute 0)))
        project (io/file root "project")
        config (io/file root "gitconfig")
        hooks (io/file root "hooks")
        env (into {} (remove (fn [[k _]] (str/starts-with? k "GIT_"))) (System/getenv))]
    (.mkdir project)
    (.mkdir hooks)
    (spit config (str "[user]\n name = Release Test\n email = release@example.invalid\n"
                      "[commit]\n gpgSign = false\n[core]\n hooksPath = " hooks "\n"))
    (try
      (binding [shell/*sh-env* (assoc env "GIT_CONFIG_NOSYSTEM" "1" "GIT_CONFIG_GLOBAL" (str config))]
        (git project "init" "-b" "master")
        (spit (io/file project "release.edn")
              (pr-str (merge (edn/read-string (slurp "examples/release.edn"))
                             readme-test/config {:branch "master"})))
        (spit (io/file project "CHANGELOG.md") initial)
        (spit (io/file project "README.md") readme-test/initial)
        (git project "add" ".")
        (git project "commit" "-m" "Initial")
        (f project root hooks))
      (finally
        (doseq [file (reverse (file-seq root))] (io/delete-file file true))))))

(deftest preparation-test
  ;; Preparation makes exactly one local two-file commit and no remote or tag changes.
  (with-project
    (fn [project root _]
      (let [remote (io/file root "remote.git")
            before-date (str (LocalDate/now ZoneOffset/UTC))]
        (git root "init" "--bare" (str remote))
        (git project "remote" "add" "origin" (str remote))
        (git project "push" "origin" "master")
        (let [remote-before (git remote "rev-parse" "master")
              result (release/prepare project)
              sections (:sections (notes/parse (slurp (io/file project "CHANGELOG.md"))))]
          (is (= "0.1.2" (:version result)))
          (is (= (readme-test/render readme-test/initial (:version result))
                 (:out (shell/sh "git" "show" "HEAD:README.md" :dir project))))
          (is (= (:sha result) (git project "rev-parse" "HEAD")))
          (is (= "2" (git project "rev-list" "--count" "HEAD")))
          (is (= "Release v0.1.2" (git project "log" "-1" "--format=%s")))
          (is (= "CHANGELOG.md\nREADME.md" (git project "diff-tree" "--no-commit-id" "--name-only" "-r" "HEAD")))
          (is (contains? (set [before-date (str (LocalDate/now ZoneOffset/UTC))]) (:date (second sections))))
          (is (str/blank? (:body (first sections))))
          (is (= "Prior notes\n" (:body (last sections))))
          (is (= "" (git project "status" "--porcelain")))
          (is (= "" (git project "tag")))
          (is (= remote-before (git remote "rev-parse" "master"))))))))

(deftest rejected-preparation-test
  ;; Guard and validation failures must preserve HEAD, index, and changelog bytes.
  (doseq [scenario [:staged :unstaged :untracked :branch :empty :bad-config :detached :invalid :duplicate :readme-missing :readme-duplicate :shallow]]
    (testing (name scenario)
      (with-project
        (fn [project root _]
          (case scenario
            :staged (do (spit (io/file project "extra") "change") (git project "add" "extra"))
            :unstaged (spit (io/file project "CHANGELOG.md") "changed" :append true)
            :untracked (spit (io/file project "extra") "change")
            :branch (git project "checkout" "-b" "other")
            :detached (git project "checkout" "--detach")
            :invalid (do (spit (io/file project "CHANGELOG.md") "invalid")
                         (git project "commit" "-am" "Invalid notes"))
            :duplicate (do (spit (io/file project "CHANGELOG.md")
                                 (str initial "\n## [0.1.3] - 2025-01-01\nAlready present\n"))
                           (git project "commit" "-am" "Duplicate next version"))
            :readme-missing (do (spit (io/file project "README.md") "No markers")
                                (git project "commit" "-am" "Invalid README"))
            :readme-duplicate (do (spit (io/file project "README.md")
                                        (str readme-test/initial "<!-- release-install:start -->"))
                                  (git project "commit" "-am" "Duplicate README marker"))
            :bad-config (do (spit (io/file project "release.edn") "{}")
                            (git project "commit" "-am" "Bad config"))
            :empty (do (spit (io/file project "CHANGELOG.md") "## [Unreleased]\n")
                       (git project "commit" "-am" "Empty"))
            :shallow nil)
          (let [directory (if (= scenario :shallow)
                            (let [clone (io/file root "shallow")]
                              (git root "clone" "--depth=1" (str "file://" (.getAbsolutePath project)) (str clone))
                              clone)
                            project)
                file (io/file directory "CHANGELOG.md")
                before [(git directory "rev-parse" "HEAD") (git directory "status" "--porcelain") (slurp file) (slurp (io/file directory "README.md"))]]
            (is (thrown? Exception (release/prepare directory)))
            (when (= scenario :shallow)
              (doseq [preview? [true false]]
                (is (thrown-with-msg? Exception #"complete history"
                                      (release/write-notes directory nil nil preview?)))))
            (is (= before [(git directory "rev-parse" "HEAD") (git directory "status" "--porcelain") (slurp file) (slurp (io/file directory "README.md"))]))))))))

(deftest failed-commit-test
  ;; A real rejecting hook leaves the prepared changes available for inspection.
  (with-project
    (fn [project _ hooks]
      (let [head (git project "rev-parse" "HEAD")
            hook (io/file hooks "pre-commit")]
        (spit hook "#!/bin/sh\nexit 1\n")
        (.setExecutable hook true)
        (is (thrown? clojure.lang.ExceptionInfo (release/prepare project)))
        (is (= head (git project "rev-parse" "HEAD")))
        (is (= (readme-test/render readme-test/initial "0.1.2")
               (slurp (io/file project "README.md"))))
        (is (not (str/blank? (git project "status" "--porcelain"))))
        (is (= "0.1.2" (:source (notes/select-notes (slurp (io/file project "CHANGELOG.md")) "0.1.2" false))))))))

(deftest post-commit-document-postconditions-test
  ;; Successful hooks must not hide dirty output or amended release coordinates.
  (doseq [[label commands message dirty?]
          [["worktree" "printf '\nHook output\n' >> README.md\n"
            "Release worktree or index changed" true]
           ["index" "printf '\nHook output\n' >> README.md\ngit add README.md\n"
            "Release worktree or index changed" true]
           ["amended coordinates"
            (str "sed 's/0.1.2/9.9.9/g' README.md > changed\nmv changed README.md\n"
                 "git add README.md\ngit -c core.hooksPath=/dev/null commit --amend --no-edit\n")
            "Release committed document changed" false]]]
    (testing label
      (with-project
        (fn [project _ hooks]
          (let [hook (io/file hooks "post-commit")]
            (spit hook (str "#!/bin/sh\nset -eu\n" commands))
            (.setExecutable hook true)
            (is (thrown-with-msg? clojure.lang.ExceptionInfo (re-pattern message)
                                  (release/prepare project)))
            (is (= "2" (git project "rev-list" "--count" "HEAD")))
            (is (= dirty? (not (str/blank? (git project "status" "--porcelain")))))
            (if dirty?
              (is (str/includes? (slurp (io/file project "README.md")) "Hook output"))
              (is (str/includes? (git project "show" "HEAD:README.md") "9.9.9")))
            (is (= "" (git project "tag")))
            (is (= "" (git project "remote")))))))))

(deftest post-commit-history-postconditions-test
  ;; Hooks cannot add paths or replace ancestry while preserving count and documents.
  (doseq [[label commands message]
          [["extra path"
            (str "printf 'Hook output\n' > unrelated.txt\ngit add unrelated.txt\n"
                 "git -c core.hooksPath=/dev/null commit --amend --no-edit\n")
            "Release changed paths differ"]
           ["replaced parent"
            (str "parent=$(printf 'Replacement root\n' | git commit-tree HEAD^: )\n"
                 "commit=$(printf 'Replacement release\n' | git commit-tree HEAD: -p \"$parent\")\n"
                 "git update-ref HEAD \"$commit\"\n")
            "Release history changed"]]]
    (testing label
      (with-project
        (fn [project _ hooks]
          (let [original-head (git project "rev-parse" "HEAD")
                hook (io/file hooks "post-commit")]
            (spit hook (str "#!/bin/sh\nset -eu\n" commands))
            (.setExecutable hook true)
            (is (thrown-with-msg? clojure.lang.ExceptionInfo (re-pattern message)
                                  (release/prepare project)))
            (is (= "2" (git project "rev-list" "--count" "HEAD")))
            (is (= "" (git project "status" "--porcelain")))
            (is (= (readme-test/render readme-test/initial "0.1.2")
                   (:out (shell/sh "git" "show" "HEAD:README.md" :dir project))))
            (is (str/includes? (git project "show" "HEAD:CHANGELOG.md") "[0.1.2]"))
            (if (= label "extra path")
              (do
                (is (= original-head (git project "rev-parse" "HEAD^")))
                (is (= "Hook output" (git project "show" "HEAD:unrelated.txt"))))
              (is (not= original-head (git project "rev-parse" "HEAD^"))))
            (is (= "" (git project "tag")))
            (is (= "" (git project "remote")))))))))

(deftest export-notes-test
  (with-project
    (fn [project root _]
      (let [file (io/file root "notes.md")
            output (io/file root "outputs")
            export #(release/write-notes project file output %)]
        (is (thrown? Exception (export false)))
        (is (not (.exists file)))
        (is (not (.exists output)))
        (is (= "Unreleased" (:source (export true))))
        (is (= "\nNew feature\n" (slurp file)))
        (is (str/includes? (slurp output) "preparation-required=true\n"))
        (let [{:keys [sha]} (release/prepare project)]
          (spit output "existing=value\n")
          (spit (io/file project "CHANGELOG.md") "Not committed")
          (is (= "0.1.2" (:source (export false))))
          (is (= (str "existing=value\nsha=" sha "\nversion=0.1.2\ntag=v0.1.2\n"
                      "source=0.1.2\npreparation-required=false\n") (slurp output)))
          (is (= "\nNew feature\n" (slurp file))))))))

(deftest consumer-cli-test
  ;; Exercise the example aliases against a temporary file-backed Maven repository.
  (with-project
    (fn [project root _]
      (let [deps (edn/read-string (slurp "examples/deps.edn"))
            settings (edn/read-string (slurp "examples/release.edn"))
            repository (io/file root "maven")
            env (-> shell/*sh-env*
                    (dissoc "CLOJARS_USERNAME" "CLOJARS_PASSWORD")
                    (assoc "CLOJARS_URL" (str (.toURI repository))
                           "GITHUB_REF" "refs/heads/main" "GITHUB_REPOSITORY" "example/widget"))
            run (fn [& args] (apply shell/sh "clojure" "-Srepro" (concat args [:dir project :env env])))
            output (io/file root "outputs")
            body (io/file root "body")]
        (git project "branch" "-m" "main")
        (spit (io/file project "release.edn") (pr-str (assoc settings :series "2.3")))
        (spit (io/file project "deps.edn")
              (pr-str (assoc-in deps [:aliases :build :deps 'io.github.hugoduncan/project-tooling-setup]
                                {:local/root (.getCanonicalPath (io/file "."))})))
        (spit (io/file project ".gitignore") "/.cpcache/\n/target/\n")
        (spit (io/file project "LICENSE") "Test license")
        (.mkdir (io/file project "src"))
        (spit (io/file project "src/widget.clj") "(ns widget)\n")
        (git project "add" ".")
        (git project "commit" "-m" "Configure build")
        (let [result (run "-T:build" "prepare")]
          (is (zero? (:exit result)) (:err result)))
        (is (= "CHANGELOG.md" (git project "diff" "--name-only" "HEAD^" "HEAD")))
        (is (= "Release v2.3.3" (git project "log" "-1" "--format=%s")))
        (let [result (run "-T:build" "notes" ":dispatch" "true" ":preview" "false"
                          ":notes-file" (pr-str (str body)) ":github-output" (pr-str (str output)))]
          (is (zero? (:exit result)) (:err result))
          (is (str/includes? (slurp output) "tag=v2.3.3\n")))
        (let [result (run "-T:build:deploy" "deploy")]
          (is (not (zero? (:exit result))))
          (is (str/includes? (:err result) "Missing deployment credential") (:err result))
          (is (not (.exists (io/file project "target")))))
        (let [result (run "-T:build" "jar")]
          (is (zero? (:exit result)) (:err result)))
        (with-open [jar (java.util.jar.JarFile. (io/file project "target/widget-2.3.3.jar"))]
          (is (.getEntry jar "widget.clj"))
          (is (.getEntry jar "LICENSE"))
          (let [path "META-INF/maven/org.example/widget/pom.xml"
                pom (slurp (io/file project "target/classes" path))]
            (is (= pom (slurp (.getInputStream jar (.getEntry jar path)))))
            (is (str/includes? pom "<version>2.3.3</version>"))
            (is (str/includes? pom "https://github.com/example/widget"))
            (is (not (re-find #"deps-deploy|tools.build|project-tooling-setup" pom)))))
        (let [deployed (io/file root "deployed")
              result (shell/sh "clojure" "-Srepro" "-T:build:deploy" "deploy"
                               ":github-output" (pr-str (str deployed))
                               :dir project :env (assoc env "CLOJARS_USERNAME" "fixture"
                                                        "CLOJARS_PASSWORD" "fixture"))]
          (is (zero? (:exit result)) (:err result))
          (doseq [[key extension] [["jar-file" "jar"] ["pom-file" "pom"]]]
            (let [path (second (re-find (re-pattern (str "(?m)^" key "=(.+)$")) (slurp deployed)))
                  remote (io/file repository (str "org/example/widget/2.3.3/widget-2.3.3." extension))]
              (is (= -1 (Files/mismatch (.toPath (io/file project path)) (.toPath remote)))))))))))

(defn -main [& _]
  (let [result (try (clojure.test/run-tests 'hugoduncan.release.notes-test
                                            'hugoduncan.release.readme-test
                                            'hugoduncan.release-test)
                    (finally (shutdown-agents)))]
    (when-not (clojure.test/successful? result) (System/exit 1))))
